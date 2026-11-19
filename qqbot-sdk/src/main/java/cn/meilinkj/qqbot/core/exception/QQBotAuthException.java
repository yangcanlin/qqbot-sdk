package cn.meilinkj.qqbot.core.exception;

/**
 * 获取 access_token 失败异常，携带平台返回的业务错误码。
 *
 * <p>{@link #isFatal()} 为 {@code true} 表示凭证/应用状态类永久错误（如 10004 机器人不存在、
 * 11251 appid 错误、11243 token 校验不通过），修改 appId/appSecret 或联系平台前重试不可能成功；
 * 为 {@code false} 表示网络异常、HTTP 5xx/429 或未知错误等暂时性失败，可以重试。</p>
 */
public class QQBotAuthException extends QQBotException {

    private final int platformCode;
    private final boolean fatal;

    public QQBotAuthException(String message, int platformCode, boolean fatal) {
        super(message);
        this.platformCode = platformCode;
        this.fatal = fatal;
    }

    /** 平台业务错误码，无法解析时为 0。 */
    public int getPlatformCode() {
        return platformCode;
    }

    /** 是否永久错误（重试不可恢复）。 */
    public boolean isFatal() {
        return fatal;
    }
}
