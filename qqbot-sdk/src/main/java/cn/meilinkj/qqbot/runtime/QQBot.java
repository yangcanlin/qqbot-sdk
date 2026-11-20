package cn.meilinkj.qqbot.runtime;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.event.QQBotEventBus;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.plugin.QQBotPluginRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 一台机器人实例（2.0+）：凭证 + 客户端 + 事件总线 + 插件注册表 + 运行状态。
 *
 * <p>一个进程可以跑任意多台实例，每台有自己的连接、事件通道与插件装配，
 * 事件对象通过 {@code e.bot()} 表明自己来自哪一台，回复时不会拿错凭证：</p>
 *
 * <pre>{@code
 * QQBot main = QQBot.of("main", QQBotConfig.builder(appId, appSecret).build());
 * main.bus().on(GroupMessageCreateEvent.class)
 *          .register(e -> e.bot().client().group().replyText(e.getGroupOpenid(), e.getId(), "收到"));
 * main.start();
 *
 * QQBot backup = QQBot.of(QQBotDefinition.builder("backup", backupConfig).passive(true).build());
 * backup.start();   // 保持连接，但不派发业务事件
 * }</pre>
 *
 * <p>多台实例统一增删改查用 {@link QQBotManager}；只想跑一台时直接用本类的 {@code of}。</p>
 */
public final class QQBot implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(QQBot.class);

    private final QQBotDefinition definition;
    private final QQBotClient client;
    private final QQBotEventBus bus;
    private final QQBotPluginRegistry plugins;
    private final AtomicReference<QQBotStatus> status = new AtomicReference<>(QQBotStatus.STOPPED);
    private final GatewayLifecycleListener statusListener;

    private QQBot(QQBotDefinition definition) {
        this.definition = Objects.requireNonNull(definition, "definition 不能为空");
        this.client = new QQBotClient(definition.config(), definition.name());
        this.bus = client.bus();
        this.bus.bindBot(this);
        this.bus.setPassive(definition.passive());
        this.plugins = new QQBotPluginRegistry(this);
        this.statusListener = new GatewayLifecycleListener() {
            @Override
            public void onConnected(String sessionId, boolean resumed) {
                status.set(QQBotStatus.CONNECTED);
            }

            @Override
            public void onReconnecting(int attempt, long delayMs, String mode) {
                status.set(QQBotStatus.RECONNECTING);
            }

            @Override
            public void onFatal(int code, String message) {
                status.set(QQBotStatus.FATAL);
            }

            @Override
            public void onShutdown() {
                status.set(QQBotStatus.STOPPED);
            }
        };
        client.onGatewayLifecycle(statusListener);
    }

    public static QQBot of(QQBotDefinition definition) {
        return new QQBot(definition);
    }

    /** 用配置构造一台自动启动、非备机的实例。 */
    public static QQBot of(String name, QQBotConfig config) {
        return new QQBot(QQBotDefinition.of(name, config));
    }

    public String name() {
        return definition.name();
    }

    public QQBotDefinition definition() {
        return definition;
    }

    /** 接口调用入口（发消息、群管理、富媒体等）。 */
    public QQBotClient client() {
        return client;
    }

    /** 本实例的事件总线：订阅、拦截、去重、诊断。 */
    public QQBotEventBus bus() {
        return bus;
    }

    /** 本实例的插件注册表：动态安装、停用、卸载功能插件。 */
    public QQBotPluginRegistry plugins() {
        return plugins;
    }

    public QQBotStatus status() {
        return status.get();
    }

    /** 备机模式：网关连接与生命周期回调照常，业务事件直接丢弃。 */
    public boolean isPassive() {
        return bus.isPassive();
    }

    /** 运行时切换备机模式，主备即时互换（已排队的事件不受影响）。 */
    public void passive(boolean passive) {
        bus.setPassive(passive);
    }

    /**
     * 启动网关连接。已连接或正在连接时重复调用只记日志，不会重复建连；
     * 从 {@link QQBotStatus#FATAL} 恢复需要再次调用本方法。
     */
    public synchronized QQBot start() {
        QQBotStatus current = status.get();
        if (current == QQBotStatus.CONNECTED || current == QQBotStatus.CONNECTING) {
            log.debug("机器人 {} 已在运行（{}），忽略重复 start()", name(), current);
            return this;
        }
        status.set(QQBotStatus.CONNECTING);
        try {
            client.start();
        } catch (RuntimeException | Error e) {
            // 状态留在 CONNECTING 会让后续 start() 被"已在运行"挡掉，机器永远起不来
            status.set(QQBotStatus.STOPPED);
            throw e;
        }
        log.info("机器人 {} 启动中（appId={}，备机={}）", name(), definition.config().getAppId(), isPassive());
        return this;
    }

    /** 主动断开网关，保留事件总线、插件登记与 HTTP 资源，可再次 {@link #start()}。 */
    public synchronized void stop() {
        client.stop();
        status.set(QQBotStatus.STOPPED);
        log.info("机器人 {} 已断开网关", name());
    }

    /** 断开网关、卸载全部插件并释放线程与连接池；本实例不可再启动。 */
    @Override
    public synchronized void close() {
        plugins.shutdown();
        client.removeGatewayLifecycle(statusListener);
        client.shutdown();
        status.set(QQBotStatus.STOPPED);
        log.info("机器人 {} 已释放", name());
    }

    /** 实例状态、总线登记与插件清单的多行快照，启动日志与排查用。 */
    public String describe() {
        return String.format(Locale.ROOT, "机器人 %s：%s（appId=%s 备机=%s）%n%s%s",
                name(), status.get(), definition.config().getAppId(), isPassive(),
                bus.describe(), plugins.describe());
    }

    @Override
    public String toString() {
        return "QQBot[" + name() + " " + status.get() + "]";
    }
}
