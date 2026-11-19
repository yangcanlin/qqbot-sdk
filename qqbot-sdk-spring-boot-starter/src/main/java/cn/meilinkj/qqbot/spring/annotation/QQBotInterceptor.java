package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.core.event.BotEvent;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注解式拦截器（2.0+）：在全部处理器之前判定，返回
 * {@link cn.meilinkj.qqbot.core.event.Decision#proceed()}/{@code block()}
 * 或 {@code Decision.pending(handle)}。
 *
 * <p>方法签名：一个事件参数或"事件 + {@code EventContext}"两个参数，返回值必须是
 * {@code Decision}。需要边执行边定论时，进入方法就先 {@code handle.proceed()} 或
 * {@code handle.block()}，之后 {@code return Decision.pending(handle)}。</p>
 *
 * <pre>{@code
 * @Component
 * @Order(10)                                    // 在签到插件（@Order(100)）之前判定
 * public class BlacklistInterceptor {
 *
 *     @QQBotInterceptor(value = GroupMessageCreateEvent.class, failClosed = true, byConversation = true)
 *     public Decision check(GroupMessageCreateEvent event, EventContext ctx) {
 *         return blacklist.contains(event.getMemberOpenid())
 *                 ? Decision.block("黑名单成员") : Decision.proceed();
 *     }
 * }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface QQBotInterceptor {

    /** 拦截的事件类型；为空则取方法参数类型。 */
    Class<? extends BotEvent>[] value() default {};

    /** 归属的机器人实例名；为空表示所有实例。 */
    String[] bots() default {};

    /** 拦截器之间的顺序，数字小的先判定；不填则继承 Bean 的 {@code @Order}。 */
    int order() default Integer.MIN_VALUE;

    /** 本拦截器抛异常或待决超时时按"拦下"处理，权限与黑名单类建议开启。 */
    boolean failClosed() default false;

    /** 按会话串行：同一条会话的前后事件严格顺序判定。 */
    boolean byConversation() default false;
}
