package cn.meilinkj.qqbot.spring.annotation;

/**
 * 网关连接生命周期事件模型（1.2.0+），供 {@link QQBotLifecycle} 按参数类型分发，
 * 与接口式 {@code GatewayLifecycleListener} 的四个回调一一对应。
 *
 * <p>回调在网关调度线程执行，方法应尽快返回；异常仅记录日志。</p>
 */
public sealed interface GatewayLifecycleEvent {

    /** 鉴权成功：首次 READY 或断线后 RESUMED。 */
    record Connected(String sessionId, boolean resumed) implements GatewayLifecycleEvent {
    }

    /** 计划第 attempt 次退避重连，delayMs 后发起，mode 为 identify 或 resume。 */
    record Reconnecting(int attempt, long delayMs, String mode) implements GatewayLifecycleEvent {
    }

    /** 不可恢复错误，网关已停止重连；修复后需显式 start()。code 无法判定时为 0。 */
    record Fatal(int code, String message) implements GatewayLifecycleEvent {
    }

    /** 网关因 shutdown() 停止。 */
    record Shutdown() implements GatewayLifecycleEvent {
    }
}
