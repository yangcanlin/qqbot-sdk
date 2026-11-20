package cn.meilinkj.qqbot.core.event;

/**
 * 订阅登记项（内部）：一次登记 = 一条，包含该登记的全部事件类型。
 *
 * <p>1.x 的重复触发问题正是"一个方法按类型逐个登记成多条"造成的：
 * 一条 {@code GuildCreateEvent} 会同时命中父类 {@code GuildEvent} 与子类自己的登记。
 * 2.0 起一条登记内部用类型集合判定，命中一次只执行一次。</p>
 */
abstract class Subscription<E extends BotEvent> {

    private final String id;
    private final String owner;
    private final int order;
    private final Class<?>[] targets;
    private final java.util.function.Function<? super E, ?> partitionKey;

    volatile boolean enabled = true;
    volatile boolean registered = true;

    Subscription(String id, String owner, int order, Class<?>[] targets,
                 java.util.function.Function<? super E, ?> partitionKey) {
        this.id = id;
        this.owner = owner;
        this.order = order;
        this.targets = EventTargets.normalize(targets);
        this.partitionKey = partitionKey;
    }

    String id() {
        return id;
    }

    String owner() {
        return owner;
    }

    int order() {
        return order;
    }

    Class<?>[] targets() {
        return targets;
    }

    java.util.function.Function<? super E, ?> partitionKey() {
        return partitionKey;
    }

    boolean matches(BotEvent event) {
        return EventTargets.matches(targets, event);
    }

    String describeTargets() {
        return EventTargets.describe(targets);
    }
}
