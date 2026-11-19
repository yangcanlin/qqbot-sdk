package cn.meilinkj.qqbot.spring.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注解式订阅网关连接生命周期事件（1.2.0+），与 {@link QQBotEvent} 同一套签名规则：
 * 方法必须且只能有一个参数，参数类型须为 {@link GatewayLifecycleEvent} 的实现
 * （Connected / Reconnecting / Fatal / Shutdown）。
 *
 * <pre>{@code
 * @QQBotLifecycle
 * public void onReady(GatewayLifecycleEvent.Connected connected) {
 *     log.info("网关就绪 session={} resumed={}", connected.sessionId(), connected.resumed());
 * }
 *
 * @QQBotLifecycle({GatewayLifecycleEvent.Fatal.class, GatewayLifecycleEvent.Shutdown.class})
 * public void onStopped(GatewayLifecycleEvent event) { ... }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface QQBotLifecycle {

    /**
     * 订阅的生命周期事件类型，可指定多个；为空则按方法唯一参数类型推断。
     * 显式指定时，每个类型必须可赋给方法参数类型。
     */
    Class<? extends GatewayLifecycleEvent>[] value() default {};
}
