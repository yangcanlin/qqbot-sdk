package cn.meilinkj.qqbot.core.event;

import java.util.Objects;
import java.util.function.Function;

/**
 * 拦截器登记构造器（2.0+）：{@code bus.intercept(事件类型).order(10).failClosed(true).register(...)}。
 *
 * @param <E> 事件类型
 */
public final class QQBotInterceptorBuilder<E extends BotEvent> {

    private final QQBotEventBus bus;
    private final String owner;
    private final Class<?>[] targets;
    private int order;
    private boolean failClosed;
    private Function<? super E, ?> partitionKey;

    QQBotInterceptorBuilder(QQBotEventBus bus, String owner, Class<?>[] targets, int defaultOrder) {
        this.bus = Objects.requireNonNull(bus, "bus 不能为空");
        this.owner = owner;
        this.targets = targets;
        this.order = defaultOrder;
    }

    /** 拦截器之间的顺序：数字小的先判定。插件内登记默认继承插件 order，其余为 0。 */
    public QQBotInterceptorBuilder<E> order(int order) {
        this.order = order;
        return this;
    }

    /** 拦截器自身抛异常或待决超时时按"拦下"处理，权限/黑名单类建议开启。默认放行。 */
    public QQBotInterceptorBuilder<E> failClosed(boolean failClosed) {
        this.failClosed = failClosed;
        return this;
    }

    /**
     * 拦截器决定分区归属：同一分区键的事件严格串行，
     * 后到的事件会排队等到前一条的待决判定出结论后再分发。
     */
    public QQBotInterceptorBuilder<E> partitionKey(Function<? super E, ?> extractor) {
        this.partitionKey = Objects.requireNonNull(extractor, "extractor 不能为空");
        return this;
    }

    /** 按会话串行（同 {@link QQBotListenerBuilder#partitionByConversation()}）。 */
    @SuppressWarnings("unchecked")
    public QQBotInterceptorBuilder<E> partitionByConversation() {
        this.partitionKey = (Function<? super E, ?>) (Function<?, ?>) PartitionKeys.CONVERSATION;
        return this;
    }

    /** 完成登记，返回可开关/撤销的句柄。 */
    public QQBotHandle register(QQBotEventInterceptor<? super E> interceptor) {
        Objects.requireNonNull(interceptor, "interceptor 不能为空");
        return bus.registerInterceptor(new InterceptorSubscription<>(bus.nextId("I"), owner, order,
                targets, partitionKey, interceptor, failClosed || interceptor.failClosed()));
    }
}
