package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.api.request.GuildAnnouncementRequest;

import java.util.List;

/**
 * 频道公告对象（官方 Announces 对象），创建频道公告的响应体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/announces/post_guild_announces.html">创建频道公告</a>
 *
 * <p>字段取自官方响应示例（guild_id / channel_id / message_id / announces_type / recommend_channels），
 * 完整定义以官方 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/announces/model.html#Announces">Announces 模型页</a>为准；
 * 推荐子频道元素复用请求侧的 {@link GuildAnnouncementRequest.RecommendChannel}。</p>
 */
public class GuildAnnouncement {

    /** 频道 id */
    @JsonProperty("guild_id")
    private String guildId;

    /** 子频道 id */
    @JsonProperty("channel_id")
    private String channelId;

    /** 消息 id；推荐子频道类型的公告该值为空串 */
    @JsonProperty("message_id")
    private String messageId;

    /** 公告类别 */
    @JsonProperty("announces_type")
    private Integer announcesType;

    /** 推荐子频道列表 */
    @JsonProperty("recommend_channels")
    private List<GuildAnnouncementRequest.RecommendChannel> recommendChannels;

    public String getGuildId() {
        return guildId;
    }

    public String getChannelId() {
        return channelId;
    }

    public String getMessageId() {
        return messageId;
    }

    public Integer getAnnouncesType() {
        return announcesType;
    }

    public List<GuildAnnouncementRequest.RecommendChannel> getRecommendChannels() {
        return recommendChannels;
    }
}
