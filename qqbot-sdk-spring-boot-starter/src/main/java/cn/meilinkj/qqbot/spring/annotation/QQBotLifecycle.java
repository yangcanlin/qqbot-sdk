package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.runtime.QQBot;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注解式订阅网关连接生命周期（2.0+）。
 *
 * <p>方法签名：一个生命周期事件参数，或"生命周期事件 + {@link QQBot}"两个参数
 * （多台机器人时用第二个参数区分是谁连上/掉线）。</p>
 *
 * <pre>{@code
 * @QQBotLifecycle
 * public void onReady(GatewayLifecycleEvent.Connected connected, QQBot bot) {
 *     log.info("机器人 {} 网关就绪 session={} resumed={}", bot.name(), connected.sessionId(), connected.resumed());
 * }
 *
 * @QQBotLifecycle({GatewayLifecycleEvent.Fatal.class, GatewayLifecycleEvent.Shutdown.class})
 * public void onStopped(GatewayLifecycleEvent event) { ... }
 * }</pre>
 *
 * <p>回调在网关调度线程执行，需尽快返回；备机同样会收到这些回调。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface QQBotLifecycle {

    /** 订阅的生命周期事件类型；为空则按方法参数类型推断。显式指定时每个类型须可赋给参数类型。 */
    Class<? extends GatewayLifecycleEvent>[] value() default {};

    /** 归属的机器人实例名；为空表示所有实例。 */
    String[] bots() default {};
}
