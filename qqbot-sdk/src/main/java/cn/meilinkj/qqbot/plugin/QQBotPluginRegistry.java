package cn.meilinkj.qqbot.plugin;

import cn.meilinkj.qqbot.core.event.QQBotEventBus;
import cn.meilinkj.qqbot.core.event.QQBotHandle;
import cn.meilinkj.qqbot.core.event.QQBotScope;
import cn.meilinkj.qqbot.runtime.QQBot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 插件注册表（2.0+）：一台机器人一份，负责插件的动态安装、停用、卸载与快照。
 *
 * <p>安装即生效，卸载即彻底撤销：注册表用 {@code scope.close()} 撤销插件登记的全部
 * 拦截器与处理器，所以卸载不需要业务代码记住"这个插件当初订阅了什么"。</p>
 *
 * <p>停用与卸载的差别只在是否保留登记：{@code disable} 关闭开关（不再接新事件，
 * 已在执行的事件跑完，可随时 {@code enable} 恢复）；{@code unregister} 连登记一起撤销。</p>
 *
 * <p>线程安全：所有变更操作在同一把锁上串行，读操作返回快照。插件钩子（
 * {@code onEnable}/{@code onDisable}）在持锁期间执行，最长等待 5 秒，
 * 钩子内不要再回调注册表。</p>
 */
public final class QQBotPluginRegistry {

    private static final Logger log = LoggerFactory.getLogger(QQBotPluginRegistry.class);
    private static final long HOOK_TIMEOUT_MS = 5_000;

    private final QQBot bot;
    private final QQBotEventBus bus;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public QQBotPluginRegistry(QQBot bot) {
        this.bot = Objects.requireNonNull(bot, "bot 不能为空");
        this.bus = bot.bus();
    }

    /**
     * 安装插件：开作用域 → {@code bind} → {@code onEnable}。
     *
     * @return 安装快照
     * @throws IllegalArgumentException id 为空
     * @throws IllegalStateException    id 已被占用，或 bind/onEnable 抛异常（已回滚）
     */
    public synchronized QQBotPluginInfo register(QQBotPlugin plugin) {
        Objects.requireNonNull(plugin, "plugin 不能为空");
        String id = Objects.requireNonNull(plugin.id(), "plugin.id() 不能为空");
        if (id.isBlank()) {
            throw new IllegalArgumentException("plugin.id() 不能为空字符串");
        }
        if (entries.containsKey(id)) {
            throw new IllegalStateException(String.format(Locale.ROOT,
                    "插件 id 冲突：%s 已安装在机器人 %s 上，请先 unregister 或换一个 id", id, bot.name()));
        }
        QQBotScope scope = bus.scope(id, plugin.order());
        try {
            plugin.bind(scope);
        } catch (RuntimeException | Error e) {
            scope.close();
            throw new IllegalStateException("插件 bind 失败，已回滚登记: " + id, e);
        }
        entries.put(id, new Entry(plugin, scope, Instant.now()));
        HookResult hook = runHook(plugin, true);
        if (hook.failed()) {
            entries.remove(id);
            scope.close();
            throw new IllegalStateException("插件 onEnable 失败，已回滚安装: " + id, hook.error());
        }
        QQBotPluginInfo info = snapshot(entries.get(id));
        log.info("插件安装完成 bot={} {}", bot.name(), info);
        return info;
    }

    /**
     * 停用插件：先关闭它全部登记的开关（不接新事件、在跑的跑完），再调用 {@code onDisable}。
     *
     * @return 是否发生状态变化（已是停用状态时返回 false）
     * @throws IllegalStateException 插件未安装，或声明为 {@code required}
     */
    public synchronized boolean disable(String id) {
        Entry entry = require(id);
        if (entry.plugin.required()) {
            throw new IllegalStateException("插件声明为 required，禁止停用: " + id);
        }
        if (!entry.enabled) {
            return false;
        }
        setHandles(entry, false);
        entry.enabled = false;
        runHook(entry.plugin, false);
        log.info("插件停用 bot={} id={}", bot.name(), id);
        return true;
    }

    /**
     * 恢复已停用的插件（重新打开登记开关并再次调用 {@code onEnable}）。
     *
     * @return 是否发生状态变化
     * @throws IllegalStateException 插件未安装、已卸载，或 onEnable 抛异常（已回到停用状态）
     */
    public synchronized boolean enable(String id) {
        Entry entry = require(id);
        if (entry.enabled) {
            return false;
        }
        HookResult hook = runHook(entry.plugin, true);
        if (hook.failed()) {
            throw new IllegalStateException("插件 onEnable 失败，保持停用: " + id, hook.error());
        }
        setHandles(entry, true);
        entry.enabled = true;
        log.info("插件恢复 bot={} id={}", bot.name(), id);
        return true;
    }

    /**
     * 卸载插件：撤销其全部登记（拦截器与处理器一起走），再调用 {@code onDisable}。
     * 已在执行的事件仍会跑完，不会被强行打断。
     *
     * @return 是否找到并卸载
     * @throws IllegalStateException 插件声明为 {@code required}
     */
    public synchronized boolean unregister(String id) {
        Entry entry = entries.get(id);
        if (entry == null) {
            return false;
        }
        if (entry.plugin.required()) {
            throw new IllegalStateException("插件声明为 required，禁止卸载: " + id);
        }
        entries.remove(id);
        setHandles(entry, false);
        int revoked = entry.scope.handles().size();
        entry.scope.close();
        runHook(entry.plugin, false);
        log.info("插件卸载 bot={} id={} 撤销登记 {} 条", bot.name(), id, revoked);
        return true;
    }

    /** 已安装插件的快照，按安装先后排列。 */
    public synchronized List<QQBotPluginInfo> list() {
        List<QQBotPluginInfo> all = new ArrayList<>(entries.size());
        for (Entry entry : entries.values()) {
            all.add(snapshot(entry));
        }
        return all;
    }

    /** 按 id 取快照。 */
    public synchronized Optional<QQBotPluginInfo> find(String id) {
        Entry entry = entries.get(id);
        return entry == null ? Optional.empty() : Optional.of(snapshot(entry));
    }

    /** 按 id 取插件实例（管理端点展示配置用）。 */
    public synchronized Optional<QQBotPlugin> plugin(String id) {
        Entry entry = entries.get(id);
        return entry == null ? Optional.empty() : Optional.of(entry.plugin);
    }

    public synchronized boolean contains(String id) {
        return entries.containsKey(id);
    }

    /** 人类可读的插件与登记清单，启动日志与排查用。 */
    public synchronized String describe() {
        StringBuilder sb = new StringBuilder("插件（机器人 ").append(bot.name()).append("）\n");
        if (entries.isEmpty()) {
            sb.append("  (无)\n");
        }
        for (Entry entry : entries.values()) {
            sb.append("  ").append(snapshot(entry)).append('\n');
            for (QQBotHandle handle : entry.scope.handles()) {
                sb.append("    ").append(handle).append('\n');
            }
        }
        return sb.toString();
    }

    /** 机器人释放时卸载全部插件（{@code onDisable} 异常只记日志），由 {@link QQBot#close()} 调用。 */
    public synchronized void shutdown() {
        for (String id : new ArrayList<>(entries.keySet())) {
            try {
                Entry entry = entries.remove(id);
                if (entry != null) {
                    setHandles(entry, false);
                    entry.scope.close();
                    runHook(entry.plugin, false);
                }
            } catch (RuntimeException e) {
                log.warn("机器人释放时卸载插件失败 bot={} id={}", bot.name(), id, e);
            }
        }
    }

    private Entry require(String id) {
        Entry entry = entries.get(id);
        if (entry == null) {
            throw new IllegalStateException("插件未安装: " + id + "（机器人 " + bot.name() + "）");
        }
        return entry;
    }

    private static void setHandles(Entry entry, boolean enabled) {
        for (QQBotHandle handle : entry.scope.handles()) {
            handle.setEnabled(enabled);
        }
    }

    private QQBotPluginInfo snapshot(Entry entry) {
        return new QQBotPluginInfo(entry.plugin.id(), entry.plugin.order(), entry.plugin.required(),
                entry.enabled, bot.name(), entry.plugin.getClass().getName(),
                entry.scope.handles().size(), entry.installedAt);
    }

    /** 在独立守护线程上执行钩子，最多等 {@value #HOOK_TIMEOUT_MS} 毫秒。 */
    private HookResult runHook(QQBotPlugin plugin, boolean enabling) {
        AtomicReference<Throwable> error = new AtomicReference<>();
        Runnable body = () -> {
            try {
                if (enabling) {
                    plugin.onEnable(bot);
                } else {
                    plugin.onDisable(bot);
                }
            } catch (Throwable t) {
                error.set(t);
            }
        };
        Thread thread = new Thread(body, "qqbot-plugin-hook-" + bot.name() + "-" + plugin.id());
        thread.setDaemon(true);
        thread.start();
        try {
            thread.join(HOOK_TIMEOUT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new HookResult(false, e);
        }
        if (thread.isAlive()) {
            log.warn("插件钩子超时 bot={} id={} 方法={} 超过 {}ms 未返回，继续执行（钩子内不要再回调注册表）",
                    bot.name(), plugin.id(), enabling ? "onEnable" : "onDisable", HOOK_TIMEOUT_MS);
            return enabling
                    ? new HookResult(false, new IllegalStateException(
                            "onEnable 超过 " + HOOK_TIMEOUT_MS + "ms 未返回"))
                    : new HookResult(true, null);
        }
        Throwable t = error.get();
        if (t != null) {
            if (!enabling) {
                log.error("插件 onDisable 异常，忽略并继续卸载 bot={} id={}", bot.name(), plugin.id(), t);
                return new HookResult(true, null);
            }
            return new HookResult(false, t);
        }
        return new HookResult(true, null);
    }

    private record HookResult(boolean ok, Throwable error) {
        boolean failed() {
            return !ok;
        }
    }

    private static final class Entry {
        private final QQBotPlugin plugin;
        private final QQBotScope scope;
        private final Instant installedAt;
        private boolean enabled = true;

        private Entry(QQBotPlugin plugin, QQBotScope scope, Instant installedAt) {
            this.plugin = plugin;
            this.scope = scope;
            this.installedAt = installedAt;
        }
    }
}
