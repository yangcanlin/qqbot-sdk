package cn.meilinkj.qqbot.core.gateway;

/**
 * 网关连接生命周期回调（1.2.0+）。宿主应用据此感知重连进度与不可恢复错误，
 * 替代对外部轮询探测的依赖。
 *
 * <p>回调在网关调度线程执行，实现应尽快返回且不要抛异常（异常会被记录后忽略）。
 * 通过 {@code QQBotClient#onGatewayLifecycle} 注册。</p>
 */
public interface GatewayLifecycleListener {

    /** 鉴权成功：首次 READY 或断线后 RESUMED。 */
    default void onConnected(String sessionId, boolean resumed) {
    }

    /** 计划第 {@code attempt} 次退避重连，{@code delayMs} 后发起，mode 为 identify 或 resume。 */
    default void onReconnecting(int attempt, long delayMs, String mode) {
    }

    /**
     * 不可恢复错误，网关已停止重连；修复凭证/权限后显式调用 {@code start()} 才会重新连接。
     *
     * @param code 平台业务错误码或 WebSocket 关闭码，无法判定时为 0
     */
    default void onFatal(int code, String message) {
    }

    /** 网关因 {@code shutdown()} 停止。 */
    default void onShutdown() {
    }
}
