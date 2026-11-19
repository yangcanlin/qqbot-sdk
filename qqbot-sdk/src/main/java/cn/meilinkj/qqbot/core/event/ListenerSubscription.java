package cn.meilinkj.qqbot.core.event;

import java.util.function.Function;

/** 处理器登记项。 */
final class ListenerSubscription<E extends BotEvent> extends Subscription<E> implements Handler {

    private final QQBotEventHandler<? super E> listener;

    ListenerSubscription(String id, String owner, int order, Class<?>[] targets,
                         Function<? super E, ?> partitionKey, QQBotEventHandler<? super E> listener) {
        super(id, owner, order, targets, partitionKey);
        this.listener = listener;
    }

    QQBotEventHandler<? super E> listener() {
        return listener;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void invoke(BotEvent event, EventContext ctx) {
        ((QQBotEventHandler<BotEvent>) listener).onEvent(event, ctx);
    }
}
