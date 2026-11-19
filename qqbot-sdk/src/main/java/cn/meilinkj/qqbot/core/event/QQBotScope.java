package cn.meilinkj.qqbot.core.event;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 插件作用域（2.0+）：一台机器人总线下的命名空间，登记在这个作用域里的处理器与拦截器
 * 都带上插件 id，便于诊断，也可整体撤销。
 *
 * <pre>{@code
 * public class BlacklistPlugin implements QQBotPlugin {
 *     public String id() { return "blacklist"; }
 *     public int order() { return 10; }
 *
 *     public void bind(QQBotScope scope) {
 *         scope.intercept(GroupMessageCreateEvent.class)
 *              .register((e, ctx) -> hits(e) ? Decision.block("黑名单成员") : Decision.proceed());
 *     }
 * }
 * }</pre>
 *
 * <p>{@link #close()} 会撤销本作用域内全部登记；插件被 {@code disable} 或卸载时，
 * 注册表会自动调用，因此不会出现"插件关了、它的拦截规则还留着"。</p>
 */
public final class QQBotScope implements AutoCloseable {

    private final QQBotEventBus bus;
    private final String pluginId;
    private final int defaultOrder;

    QQBotScope(QQBotEventBus bus, String pluginId, int defaultOrder) {
        this.bus = Objects.requireNonNull(bus, "bus 不能为空");
        this.pluginId = Objects.requireNonNull(pluginId, "pluginId 不能为空");
        this.defaultOrder = defaultOrder;
    }

    /** 归属插件 id。 */
    public String pluginId() {
        return pluginId;
    }

    /** 本作用域登记的默认顺序（来自插件 {@code order()}）。 */
    public int defaultOrder() {
        return defaultOrder;
    }

    /** 当前作用域内的登记句柄（诊断与测试用）。 */
    public List<QQBotHandle> handles() {
        return bus.handles(pluginId);
    }

    public <E extends BotEvent> QQBotListenerBuilder<E> on(Class<E> type) {
        return new QQBotListenerBuilder<>(bus, pluginId, new Class<?>[]{type}, defaultOrder);
    }

    @SafeVarargs
    public final QQBotListenerBuilder<BotEvent> on(Class<? extends BotEvent>... types) {
        return new QQBotListenerBuilder<>(bus, pluginId, types, defaultOrder);
    }

    public <E extends BotEvent> QQBotInterceptorBuilder<E> intercept(Class<E> type) {
        return new QQBotInterceptorBuilder<>(bus, pluginId, new Class<?>[]{type}, defaultOrder);
    }

    @SafeVarargs
    public final QQBotInterceptorBuilder<BotEvent> intercept(Class<? extends BotEvent>... types) {
        return new QQBotInterceptorBuilder<>(bus, pluginId, types, defaultOrder);
    }

    /** 按官方事件名登记原始监听（收到事件体 d），排在处理器链最后。 */
    public QQBotHandle onRaw(String eventName, Consumer<JsonNode> consumer) {
        return bus.onRaw(eventName, pluginId, consumer);
    }

    /** 按官方事件名登记原始监听并指定顺序。 */
    public QQBotHandle onRaw(String eventName, int order, Consumer<JsonNode> consumer) {
        return bus.onRaw(eventName, pluginId, order, consumer);
    }

    /** 撤销本作用域内全部登记。重复调用无副作用。 */
    @Override
    public void close() {
        bus.unsubscribeAll(pluginId);
    }
}
