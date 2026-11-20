package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 素材管理「申请图片上传」请求体（POST /v2/media-images/prepare）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/material-management.html#申请图片上传">素材管理-申请图片上传</a>
 */
public class MaterialPrepareRequest {

    public static final String CONTENT_TYPE_PNG = "image/png";
    public static final String CONTENT_TYPE_JPEG = "image/jpeg";
    public static final String CONTENT_TYPE_GIF = "image/gif";
    public static final String CONTENT_TYPE_WEBP = "image/webp";

    /** 文件名（含扩展名，如 kline.png） */
    @JsonProperty("file_name")
    private String fileName;

    /** 文件大小（字节） */
    @JsonProperty("file_size")
    private Long fileSize;

    /** 图片 MIME 类型，须与文件名扩展名一致，否则 40035001 */
    @JsonProperty("content_type")
    private String contentType;

    /** 文件内容 MD5（32 位十六进制） */
    @JsonProperty("md5")
    private String md5;

    /** 文件内容 SHA1（40 位十六进制），用于上传任务登记与幂等识别 */
    @JsonProperty("sha1")
    private String sha1;

    public String getFileName() {
        return fileName;
    }

    public MaterialPrepareRequest setFileName(String fileName) {
        this.fileName = fileName;
        return this;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public MaterialPrepareRequest setFileSize(Long fileSize) {
        this.fileSize = fileSize;
        return this;
    }

    public String getContentType() {
        return contentType;
    }

    public MaterialPrepareRequest setContentType(String contentType) {
        this.contentType = contentType;
        return this;
    }

    public String getMd5() {
        return md5;
    }

    public MaterialPrepareRequest setMd5(String md5) {
        this.md5 = md5;
        return this;
    }

    public String getSha1() {
        return sha1;
    }

    public MaterialPrepareRequest setSha1(String sha1) {
        this.sha1 = sha1;
        return this;
    }
}
