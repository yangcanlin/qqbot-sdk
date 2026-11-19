package cn.meilinkj.qqbot.core.event;

import java.util.function.Function;

/** 拦截器登记项。 */
final class InterceptorSubscription<E extends BotEvent> extends Subscription<E> {

    private final QQBotEventInterceptor<? super E> interceptor;
    private final boolean failClosed;

    InterceptorSubscription(String id, String owner, int order, Class<?>[] targets,
                            Function<? super E, ?> partitionKey,
                            QQBotEventInterceptor<? super E> interceptor, boolean failClosed) {
        super(id, owner, order, targets, partitionKey);
        this.interceptor = interceptor;
        this.failClosed = failClosed;
    }

    QQBotEventInterceptor<? super E> interceptor() {
        return interceptor;
    }

    boolean failClosed() {
        return failClosed;
    }

    @SuppressWarnings("unchecked")
    Decision preHandle(BotEvent event, EventContext ctx) {
        return ((QQBotEventInterceptor<BotEvent>) interceptor).preHandle(event, ctx);
    }

    @SuppressWarnings("unchecked")
    void after(BotEvent event, EventContext ctx) {
        ((QQBotEventInterceptor<BotEvent>) interceptor).after(event, ctx);
    }
}
