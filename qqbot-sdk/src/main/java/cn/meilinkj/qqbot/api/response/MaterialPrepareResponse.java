package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 素材管理「申请图片上传」响应。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/material-management.html#申请图片上传">素材管理-申请图片上传</a>
 */
public class MaterialPrepareResponse {

    /** 上传任务 ID，4 小时内有效，超时返回 40035003 */
    @JsonProperty("upload_id")
    private String uploadId;

    /** 预签名上传 URL，用 HTTP PUT 直传图片二进制 */
    @JsonProperty("presigned_url")
    private String presignedUrl;

    /** 预签名 URL 有效期（秒），过期后需重新申请 */
    @JsonProperty("expires_in")
    private Long expiresIn;

    public String getUploadId() {
        return uploadId;
    }

    public String getPresignedUrl() {
        return presignedUrl;
    }

    public Long getExpiresIn() {
        return expiresIn;
    }
}
