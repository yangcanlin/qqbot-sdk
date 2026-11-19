package cn.meilinkj.qqbot.core.event;

/**
 * 事件处理器（2.0+，取代 1.x 的 {@code EventListener}）。
 *
 * <p>只需事件参数的场景直接写 lambda；需要读上下文（跨插件传信息、提前定论）时
 * 覆写双参数重载：</p>
 * <pre>{@code
 * bus.on(GroupAtMessageCreateEvent.class).register(e -> reply(e));
 *
 * bus.on(GroupMessageCreateEvent.class).register((e, ctx) -> {
 *     String hit = ctx.get("blacklist-hit");
 *     ...
 * });
 * }</pre>
 *
 * @param <E> 事件类型
 */
@FunctionalInterface
public interface QQBotEventHandler<E extends BotEvent> {

    /** 处理事件。异常只影响本处理器，不会中断同事件的其他处理器。 */
    void onEvent(E event);

    /** 需要 {@link EventContext} 时覆写本方法；默认忽略上下文调用单参数版本。 */
    default void onEvent(E event, EventContext ctx) {
        onEvent(event);
    }
}
