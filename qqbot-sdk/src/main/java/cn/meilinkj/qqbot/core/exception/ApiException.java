package cn.meilinkj.qqbot.core.exception;

/**
 * OpenAPI 业务错误。错误结构对齐官方文档：
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/openapi/error/error.html">错误与调试</a>
 *
 * <p>HTTP body 形如 {@code {"err_code":40034005,"message":"...","trace_id":"..."}}，
 * 部分接口使用 {@code code} 字段。trace_id 也可从响应头 {@code X-Tps-trace-ID} 获取。</p>
 */
public class ApiException extends QQBotException {

    /** 官方「错误处理与重试策略」列出的服务端内部错误码区间下界 */
    public static final long SERVER_ERROR_MIN = 50000000L;
    /** 官方「错误处理与重试策略」列出的服务端内部错误码区间上界 */
    public static final long SERVER_ERROR_MAX = 59999999L;

    private final int httpStatus;
    private final long errCode;
    private final String traceId;
    private final String rawBody;

    public ApiException(int httpStatus, long errCode, String message, String traceId, String rawBody) {
        super("QQ OpenAPI 错误 http=" + httpStatus + " err_code=" + errCode
                + " message=" + message + " trace_id=" + traceId);
        this.httpStatus = httpStatus;
        this.errCode = errCode;
        this.traceId = traceId;
        this.rawBody = rawBody;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public long getErrCode() {
        return errCode;
    }

    public String getTraceId() {
        return traceId;
    }

    public String getRawBody() {
        return rawBody;
    }

    /**
     * 304023/304024：推送/回复消息异步调用成功，等待人工审核（HTTP 201/202）。
     * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/message/send.html#错误码">发送子频道消息-错误码</a>
     */
    public boolean isPendingAudit() {
        return errCode == 304023 || errCode == 304024;
    }

    /**
     * 429：频率限制。官方 2026-12-18「错误处理与重试策略」把频控类错误排除在可重试白名单之外，
     * SDK 因此不再对 429 自动重试，需业务侧降低发送频率或改走被动回复。
     */
    public boolean isRateLimited() {
        return httpStatus == 429;
    }

    /**
     * 50000000~59999999：服务端内部错误。官方列为可重试，要求指数退避（1s、2s、4s…）加随机抖动并设总次数上限。
     * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/api-call-guide.html#错误处理与重试策略">错误处理与重试策略</a>
     */
    public boolean isServerError() {
        return errCode >= SERVER_ERROR_MIN && errCode <= SERVER_ERROR_MAX;
    }

    /** 40011027：AccessToken 无效或过期。官方要求重新调用获取 access_token 接口拿到新凭证后再重试。 */
    public boolean isTokenInvalid() {
        return errCode == 40011027;
    }

    /**
     * 官方可重试白名单：仅 {@link #isServerError()} 与 {@link #isTokenInvalid()} 两类，
     * 其余 err_code（含 429 与各业务频控码）一律不可重试；无限重试会被平台暂停该机器人的接口能力。
     */
    public boolean isRetryable() {
        return isServerError() || isTokenInvalid();
    }

    /**
     * 40064009：撤回的群消息已被**其他成员**撤回。
     * 官方自 2026-11-27 起用独立错误码区分「已被其他成员撤回」与「已被本机器人撤回」，
     * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages_message_id.delete.html#错误码">撤回群聊消息-错误码</a>
     */
    public boolean isRecalledByOtherMember() {
        return errCode == 40064009;
    }

    /** 40064010：群消息已被本机器人撤回，无法重复操作。判断口径同 {@link #isRecalledByOtherMember()}。 */
    public boolean isAlreadyRecalledByBot() {
        return errCode == 40064010;
    }

    /** 40064004：已超出群消息撤回时限（消息发送超过 2 分钟）。 */
    public boolean isRecallWindowExceeded() {
        return errCode == 40064004;
    }
}