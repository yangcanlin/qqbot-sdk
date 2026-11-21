package cn.meilinkj.qqbot.runtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * 机器人实例管理器（2.0+）：一个进程内多台实例的注册表与动态同步入口。
 *
 * <p>两种用法可以共存：</p>
 * <ul>
 *   <li><b>直接管理</b>：{@code manager.add(定义)} / {@code update} / {@code remove}，
 *       适合脚本与自建管理平台。</li>
 *   <li><b>挂载配置源</b>：{@code manager.attach(source)}，先全量同步一次，之后配置源
 *       每次推送变更都按名字做增量：新增的建实例、定义变了的重建、删掉的释放。</li>
 * </ul>
 *
 * <p>不挂载配置源也能用：{@code new QQBotManager()} 起步是零台实例，应用可以先起来，
 * 之后由管理界面逐台 {@code add(...)}。一旦挂了配置源，实例清单就以配置源为准，
 * 手工 {@code add/update/remove} 的改动会在下一次推送时被覆盖（会打 WARN）。</p>
 *
 * <pre>{@code
 * QQBotManager manager = new QQBotManager().attach(new InMemoryQQBotConfigSource(List.of(
 *         QQBotDefinition.of("main", mainConfig),
 *         QQBotDefinition.builder("backup", backupConfig).passive(true).autoStart(true).build())));
 *
 * manager.bots().forEach(b -> log.info("{}", b.describe()));
 * }</pre>
 */
public final class QQBotManager implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(QQBotManager.class);

    private final Map<String, QQBot> bots = new LinkedHashMap<>();
    private final List<QQBotManagerListener> listeners = new CopyOnWriteArrayList<>();

    private volatile QQBotConfigSource source;
    private volatile boolean closed;

    /** 挂载配置源：立即全量同步一次，并订阅后续变更。重复挂载会替换旧配置源。 */
    public synchronized QQBotManager attach(QQBotConfigSource configSource) {
        Objects.requireNonNull(configSource, "configSource 不能为空");
        ensureOpen();
        if (source != null) {
            log.warn("替换已挂载的配置源：按新配置源全量同步，新源里没有的实例会被释放");
        }
        this.source = configSource;
        sync(configSource.load());
        configSource.onChange(definitions -> {
            // 配置源的推送可能来自它自己的线程：只接受当前挂载源的推送，被关闭后的管理器不再重建实例
            if (this.source != configSource) {
                log.debug("忽略已替换配置源的推送：{}", configSource.getClass().getSimpleName());
                return;
            }
            if (closed) {
                log.debug("管理器已关闭，忽略配置源推送（{} 台定义）", definitions.size());
                return;
            }
            try {
                sync(definitions);
            } catch (RuntimeException e) {
                log.error("配置源变更同步失败，保持当前实例不变", e);
            }
        });
        return this;
    }

    /** 管理器是否已释放：关闭后不再接受挂载与同步。 */
    public boolean isClosed() {
        return closed;
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("QQBotManager 已关闭，请新建一个管理器（关闭后的实例不可复用）");
        }
    }

    /** 当前挂载的配置源，未挂载时为 null。 */
    public QQBotConfigSource source() {
        return source;
    }

    /**
     * 新增一台实例。已存在同名实例时报错，请用 {@link #update(QQBotDefinition)} 或
     * {@link #sync(Collection)}。
     */
    public synchronized QQBot add(QQBotDefinition definition) {
        Objects.requireNonNull(definition, "definition 不能为空");
        ensureOpen();
        if (bots.containsKey(definition.name())) {
            throw new IllegalStateException("机器人实例已存在: " + definition.name());
        }
        warnManualChange("新增", definition.name());
        return install(definition);
    }

    /** 新增或替换：同名实例且定义完全相同则原样保留，否则关闭旧实例并按新定义重建。 */
    public synchronized QQBot update(QQBotDefinition definition) {
        Objects.requireNonNull(definition, "definition 不能为空");
        ensureOpen();
        QQBot existing = bots.get(definition.name());
        if (existing != null && existing.definition().equals(definition)) {
            log.debug("机器人 {} 定义未变化，跳过重建", definition.name());
            return existing;
        }
        warnManualChange("改动", definition.name());
        if (existing != null) {
            uninstall(existing);
        }
        return install(definition);
    }

    /** 移除并释放一台实例。 */
    public synchronized boolean remove(String name) {
        QQBot bot = bots.remove(name);
        if (bot == null) {
            return false;
        }
        warnManualChange("移除", name);
        uninstall(bot);
        return true;
    }

    /**
     * 按名字与现有实例做增量同步：新增、重建、删除一次完成。
     *
     * @throws IllegalArgumentException 集合内出现重名定义
     */
    public synchronized Diff sync(Collection<QQBotDefinition> definitions) {
        Objects.requireNonNull(definitions, "definitions 不能为空");
        if (closed) {
            log.debug("管理器已关闭，忽略本次同步（{} 台定义）", definitions.size());
            return new Diff(List.of(), List.of(), List.of(), List.of());
        }
        Map<String, QQBotDefinition> wanted = new LinkedHashMap<>();
        for (QQBotDefinition definition : definitions) {
            Objects.requireNonNull(definition, "definition 不能为空");
            if (wanted.put(definition.name(), definition) != null) {
                throw new IllegalArgumentException("配置中存在重名机器人实例: " + definition.name());
            }
        }
        List<String> added = new ArrayList<>();
        List<String> updated = new ArrayList<>();
        List<String> unchanged = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        for (String name : new ArrayList<>(bots.keySet())) {
            if (!wanted.containsKey(name)) {
                uninstall(bots.remove(name));
                removed.add(name);
            }
        }
        for (Map.Entry<String, QQBotDefinition> entry : wanted.entrySet()) {
            QQBot existing = bots.get(entry.getKey());
            if (existing == null) {
                install(entry.getValue());
                added.add(entry.getKey());
            } else if (existing.definition().equals(entry.getValue())) {
                unchanged.add(entry.getKey());
            } else {
                uninstall(bots.remove(entry.getKey()));
                install(entry.getValue());
                updated.add(entry.getKey());
            }
        }
        if (!added.isEmpty() || !updated.isEmpty() || !removed.isEmpty()) {
            log.info("机器人实例同步完成：新增 {}，重建 {}，删除 {}，未变 {}", added, updated, removed, unchanged);
        }
        return new Diff(added, updated, removed, unchanged);
    }

    /** 按名字取实例。 */
    public synchronized Optional<QQBot> find(String name) {
        return Optional.ofNullable(bots.get(name));
    }

    /** 按名字取实例，不存在时抛异常。 */
    public synchronized QQBot get(String name) {
        QQBot bot = bots.get(name);
        if (bot == null) {
            throw new IllegalArgumentException("机器人实例不存在: " + name + "（当前有 " + bots.keySet() + "）");
        }
        return bot;
    }

    /** 第一台实例，适合"只有一个机器人"的便捷写法。没有实例时抛异常。 */
    public synchronized QQBot first() {
        if (bots.isEmpty()) {
            throw new IllegalStateException("当前没有任何机器人实例：配置里未写 qqbot.bots，也还没在运行期添加"
                    + "（manager.add(...) 或配置源推送）");
        }
        return bots.values().iterator().next();
    }

    /** 实例快照，按登记先后排列。 */
    public synchronized List<QQBot> bots() {
        return List.copyOf(bots.values());
    }

    public synchronized List<String> names() {
        return List.copyOf(bots.keySet());
    }

    /** 注册实例增删回调（用于把插件、注解订阅装配到新实例上）。 */
    public void addListener(QQBotManagerListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener 不能为空"));
    }

    public void removeListener(QQBotManagerListener listener) {
        listeners.remove(listener);
    }

    /** 启动全部实例（已连接的会跳过）。 */
    public synchronized void startAll() {
        bots.values().forEach(QQBot::start);
    }

    /** 断开全部实例网关，保留实例与登记。 */
    public synchronized void stopAll() {
        bots.values().forEach(QQBot::stop);
    }

    /**
     * 释放全部实例并关闭管理器：之后配置源再怎么推送也不会重建实例，
     * {@code attach}/{@code add}/{@code update} 会直接报错。
     */
    @Override
    public synchronized void close() {
        closed = true;
        for (String name : new ArrayList<>(bots.keySet())) {
            uninstall(bots.remove(name));
        }
        listeners.clear();
        source = null;
    }

    /** 全部实例的诊断快照。 */
    public synchronized String describe() {
        StringBuilder sb = new StringBuilder(String.format(Locale.ROOT,
                "机器人实例管理器：%d 台%s%n", bots.size(), source == null ? "" : "（配置源 " + source.getClass().getSimpleName() + "）"));
        bots.values().forEach(bot -> sb.append(bot.describe()).append('\n'));
        return sb.toString();
    }

    /**
     * 挂了配置源又以手工方式改实例时提前告警：下一次推送会按配置源覆盖，
     * 免得界面加完机器人过一阵子自己消失却查不到原因。
     */
    private void warnManualChange(String action, String name) {
        QQBotConfigSource current = source;
        if (current != null) {
            log.warn("已挂载配置源（{}）：手工{}实例 {} 不在配置源里，下一次同步会按配置源覆盖。"
                    + "要长期生效请改配置源内容，或调用 sync(...)", current.getClass().getSimpleName(), action, name);
        }
    }

    private QQBot install(QQBotDefinition definition) {
        QQBot bot = QQBot.of(definition);
        bots.put(definition.name(), bot);
        boolean ready = notifyAdded(bot);
        if (definition.autoStart()) {
            if (ready) {
                bot.start();
            } else {
                log.error("机器人 {} 的插件/订阅装配失败，本次不连接网关：修复后调用 bot.start() 或让配置源重新推送",
                        definition.name());
            }
        }
        return bot;
    }

    /**
     * 逐台通知实例加入。任一回调异常都视为这台装配失败：宁可让它停在停止状态，
     * 也不能"网关连上了、事件却没人处理"，那种状态从日志外面看不出来。
     */
    private boolean notifyAdded(QQBot bot) {
        boolean ready = true;
        for (QQBotManagerListener listener : listeners) {
            try {
                listener.onBotAdded(bot);
            } catch (RuntimeException | Error e) {
                ready = false;
                log.error("机器人 {} 装配订阅/插件失败（{}）：{}，已跳过该机启动",
                        bot.name(), listener.getClass().getSimpleName(), e.getMessage(), e);
            }
        }
        return ready;
    }

    private void uninstall(QQBot bot) {
        bot.close();
        notify(l -> l.onBotRemoved(bot));
    }

    private void notify(Consumer<QQBotManagerListener> action) {
        for (QQBotManagerListener listener : listeners) {
            try {
                action.accept(listener);
            } catch (RuntimeException e) {
                log.error("实例管理回调异常，忽略并继续", e);
            }
        }
    }

    /** 一次同步的结果，用于日志与接口回执。 */
    public record Diff(List<String> added, List<String> updated, List<String> removed, List<String> unchanged) {

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "Diff[+%s *%s -%s =%s]", added, updated, removed, unchanged);
        }
    }
}
