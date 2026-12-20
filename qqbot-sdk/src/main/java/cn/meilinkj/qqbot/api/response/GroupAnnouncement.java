package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 群公告与入群须知条目（官方 schema {@code GroupAnnouncement}），GET /v2/groups/{group_openid}/announces 的列表元素。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_announces.get.html">查询群公告列表</a>
 *
 * <p>官方响应表未标注字段必选性；入群须知（type=instruction）的 {@code pinned} 恒为 false、{@code read_count} 恒为 0，
 * 且仅在首页出现并排在最前。</p>
 */
public class GroupAnnouncement {

    /** 内容 */
    @JsonProperty("content")
    private String content;

    /** 发布时间，RFC3339 格式 */
    @JsonProperty("publish_time")
    private String publishTime;

    /** 是否置顶（入群须知恒为 false） */
    @JsonProperty("pinned")
    private Boolean pinned;

    /** 发布人 openid */
    @JsonProperty("publisher_openid")
    private String publisherOpenid;

    /** 发布人昵称 */
    @JsonProperty("publisher_name")
    private String publisherName;

    /** 已读人数（入群须知恒为 0） */
    @JsonProperty("read_count")
    private Integer readCount;

    /** 图片 URL 列表 */
    @JsonProperty("images")
    private List<String> images;

    /** 类型：announcement-公告，instruction-入群须知 */
    @JsonProperty("type")
    private String type;

    public String getContent() {
        return content;
    }

    public String getPublishTime() {
        return publishTime;
    }

    public Boolean getPinned() {
        return pinned;
    }

    public String getPublisherOpenid() {
        return publisherOpenid;
    }

    public String getPublisherName() {
        return publisherName;
    }

    public Integer getReadCount() {
        return readCount;
    }

    public List<String> getImages() {
        return images;
    }

    public String getType() {
        return type;
    }
}
