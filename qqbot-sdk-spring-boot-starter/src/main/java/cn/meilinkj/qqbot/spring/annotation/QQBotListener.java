package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.core.event.BotEvent;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注解式订阅事件（2.0+）。
 *
 * <p>方法签名限两种：一个事件参数，或"事件 + {@code EventContext}"两个参数。
 * 事件类型为空时按参数类型推断，也可显式列多个类型（一条事件对同一个方法只回调一次）。</p>
 *
 * <pre>{@code
 * @Component
 * @Order(100)                                   // Bean 级顺序，方法未写 order 时继承它
 * public class CheckInPlugin {
 *
 *     @QQBotListener(GroupMessageCreateEvent.class)
 *     public void onGroupMessage(GroupMessageCreateEvent event) { ... }
 *
 *     @QQBotListener(value = {C2CMessageCreateEvent.class, GroupMessageCreateEvent.class},
 *                    bots = "main", byConversation = true)
 *     public void onMessage(BotEvent event, EventContext ctx) {
 *         event.bot().client().group().replyText(...);   // 用来源实例的凭证回复
 *     }
 * }
 * }</pre>
 *
 * <p>本 Bean 会被装配成一个同名插件（id = Bean 名）装到匹配的每台机器人上，
 * 可用 {@code bot.plugins().disable("beanName")} 运行时停用。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface QQBotListener {

    /** 订阅的事件类型；为空则取方法参数类型。 */
    Class<? extends BotEvent>[] value() default {};

    /** 归属的机器人实例名；为空表示所有实例。名字谁都不匹配时挂载后告警，可用 qqbot.fail-on-unknown-bots 升级为启动失败。 */
    String[] bots() default {};

    /** 执行顺序，数字小的先执行；不填则继承 Bean 的 {@code @Order}。 */
    int order() default Integer.MIN_VALUE;

    /** 按会话串行：同群/同频道的事件严格顺序执行，慢处理器只堵住自己那条通道。 */
    boolean byConversation() default false;
}
