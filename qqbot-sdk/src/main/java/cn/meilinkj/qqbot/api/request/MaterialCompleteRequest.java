package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 素材管理「完成图片上传」请求体（POST /v2/media-images/complete）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/material-management.html#完成图片上传">素材管理-完成图片上传</a>
 */
public class MaterialCompleteRequest {

    /** prepare 返回的上传任务 ID，4 小时内有效 */
    @JsonProperty("upload_id")
    private String uploadId;

    /** 直传阶段 COS 返回的 ETag（文件 MD5，32 位十六进制），不一致返回 40035003 */
    @JsonProperty("md5")
    private String md5;

    public MaterialCompleteRequest() {
    }

    public MaterialCompleteRequest(String uploadId, String md5) {
        this.uploadId = uploadId;
        this.md5 = md5;
    }

    public String getUploadId() {
        return uploadId;
    }

    public MaterialCompleteRequest setUploadId(String uploadId) {
        this.uploadId = uploadId;
        return this;
    }

    public String getMd5() {
        return md5;
    }

    public MaterialCompleteRequest setMd5(String md5) {
        this.md5 = md5;
        return this;
    }
}
