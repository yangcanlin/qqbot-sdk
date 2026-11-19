package cn.meilinkj.qqbot.runtime;

/**
 * 机器人实例状态（2.0+）。
 *
 * <p>由网关生命周期回调驱动，随时可读，用于健康检查、主备切换判断与诊断输出。</p>
 */
public enum QQBotStatus {

    /** 尚未启动，或已主动断开（可再次 {@code start()}）。 */
    STOPPED,

    /** 已调用启动，正在取接入点或建立连接、等待 READY。 */
    CONNECTING,

    /** 已 READY 或 RESUMED，正常收事件。 */
    CONNECTED,

    /** 断线后退避重连中。 */
    RECONNECTING,

    /** 不可恢复错误停连（凭证永久错误、机器人下架/封禁、同错误码熔断），修复后需显式 {@code start()}。 */
    FATAL;

    /** 是否处于可收发事件的状态。 */
    public boolean isLive() {
        return this == CONNECTED;
    }

    /** 是否已经不会再自动恢复。 */
    public boolean isTerminal() {
        return this == FATAL;
    }
}
