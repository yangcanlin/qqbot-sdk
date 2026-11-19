package cn.meilinkj.qqbot.core.event;

/**
 * 事件拦截器（2.0+）：在业务处理器之前决定某条事件要不要继续分发。
 *
 * <p>拦截器整体先于所有处理器执行，彼此按登记顺序（数字小的先）排队，
 * 第一个给出 {@link Decision#block(String)} 的拦截器终止链条：本事件不再交给任何处理器，
 * 也不再交给按官方事件名注册的原始监听。</p>
 *
 * <pre>{@code
 * // 黑名单：命中就压住，签到等插件不再收到这条消息
 * bus.intercept(GroupMessageCreateEvent.class)
 *    .order(10)
 *    .failClosed(true)                       // 查库失败时按"拦下"处理
 *    .register((e, ctx) -> {
 *        if (blacklist.contains(e.getAuthor().getUser().getId())) {
 *            ctx.put("blocked-by", "blacklist");
 *            return Decision.block("黑名单成员");
 *        }
 *        return Decision.proceed();
 *    });
 * }</pre>
 *
 * <p>需要远程依据时返回 {@code Decision.pending(handle)} 进入待决，最长等待
 * {@code qqbot.decision-timeout-ms}；需要提前放行再把慢活挪走时用
 * {@code handle.proceed()} 配合 {@code ctx.runLater(...)}。</p>
 *
 * @param <E> 事件类型
 */
public interface QQBotEventInterceptor<E extends BotEvent> {

    /** 本事件的处置结论，返回 null 视为放行。 */
    Decision preHandle(E event, EventContext ctx);

    /**
     * 后置钩子：无论放行还是拦下都会调用（按执行顺序倒序），用于全量审计与耗时统计。
     * 异常只记日志。
     */
    default void after(E event, EventContext ctx) {
    }

    /**
     * 拦截器自身抛异常时的默认取向：{@code false}（默认）放行，避免一条规则挂掉导致
     * 机器人整体哑火；权限/黑名单类建议返回 {@code true}，判不出来就当拦下。
     */
    default boolean failClosed() {
        return false;
    }
}
