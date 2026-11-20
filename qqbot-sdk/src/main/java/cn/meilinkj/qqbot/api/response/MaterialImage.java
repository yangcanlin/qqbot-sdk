package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 素材管理「查询有效图片」列表项 images[]。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/material-management.html#查询有效图片">素材管理-查询有效图片</a>
 */
public class MaterialImage {

    /** 图片 ID，用于查询与删除 */
    @JsonProperty("image_id")
    private String imageId;

    /** Markdown 引用链接：qqbot-media://image/v1/&lt;token&gt; */
    @JsonProperty("url")
    private String url;

    /** 上传时的文件名 */
    @JsonProperty("file_name")
    private String fileName;

    /** 临时预览链接（外网 COS 预签名，短时效），仅供预览与自查，勿持久化存储 */
    @JsonProperty("preview_url")
    private String previewUrl;

    /** 上传时间（Unix 秒） */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 过期时间（Unix 秒），每次被消息引用后自动顺延 */
    @JsonProperty("expires_at")
    private Long expiresAt;

    public String getImageId() {
        return imageId;
    }

    public String getUrl() {
        return url;
    }

    public String getFileName() {
        return fileName;
    }

    public String getPreviewUrl() {
        return previewUrl;
    }

    public Long getCreatedAt() {
        return createdAt;
    }

    public Long getExpiresAt() {
        return expiresAt;
    }
}
