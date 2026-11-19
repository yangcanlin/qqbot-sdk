package cn.meilinkj.qqbot.core.event;

import java.util.Objects;
import java.util.function.Function;

/**
 * 处理器登记构造器（2.0+）：{@code bus.on(事件类型).order(...).partitionByConversation().register(...)}。
 *
 * @param <E> 事件类型
 */
public final class QQBotListenerBuilder<E extends BotEvent> {

    private final QQBotEventBus bus;
    private final String owner;
    private final Class<?>[] targets;
    private int order;
    private Function<? super E, ?> partitionKey;

    QQBotListenerBuilder(QQBotEventBus bus, String owner, Class<?>[] targets, int defaultOrder) {
        this.bus = Objects.requireNonNull(bus, "bus 不能为空");
        this.owner = owner;
        this.targets = targets;
        this.order = defaultOrder;
    }

    /** 执行顺序：数字小的先执行；同数字按登记先后。插件内登记默认继承插件 order，其余为 0。 */
    public QQBotListenerBuilder<E> order(int order) {
        this.order = order;
        return this;
    }

    /** 自定义分区键：返回值相同的事件排在同一通道内严格串行（如按群 openid）。 */
    public QQBotListenerBuilder<E> partitionKey(Function<? super E, ?> extractor) {
        this.partitionKey = Objects.requireNonNull(extractor, "extractor 不能为空");
        return this;
    }

    /** 按会话串行：群取 groupOpenid、频道取 guildId、子频道取 channelId，取不到则不约束顺序。 */
    @SuppressWarnings("unchecked")
    public QQBotListenerBuilder<E> partitionByConversation() {
        this.partitionKey = (Function<? super E, ?>) (Function<?, ?>) PartitionKeys.CONVERSATION;
        return this;
    }

    /** 完成登记，返回可开关/撤销的句柄。 */
    public QQBotHandle register(QQBotEventHandler<? super E> listener) {
        Objects.requireNonNull(listener, "listener 不能为空");
        return bus.registerListener(new ListenerSubscription<>(bus.nextId("L"), owner, order,
                targets, partitionKey, listener));
    }
}
