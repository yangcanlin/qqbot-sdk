package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.core.event.BotEvent;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注解式订阅网关事件（1.2.0+），对齐 Spring {@code @EventListener} 的签名推断习惯。
 *
 * <p>标注在 Spring Bean 的实例方法上，方法必须且只能有一个参数，参数类型须为
 * {@link BotEvent} 或其子类。启动时由 starter 扫描并注册到 {@code QQBotClient}，
 * 签名非法会直接启动失败（fail-fast）。</p>
 *
 * <pre>{@code
 * // 按参数类型推断订阅单一事件
 * @QQBotEvent
 * public void onAt(GroupAtMessageCreateEvent event) { ... }
 *
 * // 一个方法订阅多种事件
 * @QQBotEvent({GuildCreateEvent.class, GuildUpdateEvent.class})
 * public void onGuildChange(GuildEvent event) { ... }
 *
 * // 参数为 BotEvent 时接收全部已建模事件（未建模事件为 GenericEvent）
 * @QQBotEvent
 * public void audit(BotEvent event) { ... }
 * }</pre>
 *
 * <p>执行线程与接口式一致（事件分发线程池），单个方法异常仅记录日志、不影响其他监听器；
 * 同一事件多个方法按 Bean 的 {@code @Order} 与声明顺序依次注册执行。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface QQBotEvent {

    /**
     * 订阅的事件类型，可指定多个；为空则按方法唯一参数类型推断。
     * 显式指定时，每个类型必须可赋给方法参数类型。
     */
    Class<? extends BotEvent>[] value() default {};
}
