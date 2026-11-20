package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 素材管理「完成图片上传」响应。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/material-management.html#完成图片上传">素材管理-完成图片上传</a>
 */
public class MaterialCompleteResponse {

    /** 图片 ID，用于查询与删除 */
    @JsonProperty("image_id")
    private String imageId;

    /** Markdown 引用链接：qqbot-media://image/v1/&lt;token&gt; */
    @JsonProperty("url")
    private String url;

    /** 滑动有效期窗口（秒），每次被消息引用后顺延，默认 90 天 = 7776000 */
    @JsonProperty("ttl")
    private Long ttl;

    /** 临时预览链接（外网 COS 预签名，短时效），仅供自查，勿持久化存储 */
    @JsonProperty("preview_url")
    private String previewUrl;

    public String getImageId() {
        return imageId;
    }

    public String getUrl() {
        return url;
    }

    public Long getTtl() {
        return ttl;
    }

    public String getPreviewUrl() {
        return previewUrl;
    }
}
