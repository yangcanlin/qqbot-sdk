package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 创建频道公告请求体（消息类型公告 / 推荐子频道类型公告二选一，二者互相顶替设置）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/announces/post_guild_announces.html">创建频道公告</a>
 *
 * <p>官方语义：{@code message_id} 有值则优选将某条消息设置为成员公告（此时 {@code channel_id} 为必填）；
 * 创建推荐子频道类型的频道公告请将 {@code message_id} 设置为空，并设置对应的 {@code announces_type} 和
 * {@code recommend_channels}，会一次全部替换推荐子频道列表。</p>
 *
 * <p>官方对 {@code announces_type} 的取值在两处描述不一致：请求参数表写「0:成员公告，1:欢迎公告，默认为成员公告」，
 * 而「推荐子频道类型的频道公告」示例中使用 {@code announces_type=1}。本类不擅自解释，只做透传。</p>
 */
public class GuildAnnouncementRequest {

    /** 官方：同频道内推荐子频道最多只能创建 3 条 */
    public static final int MAX_RECOMMEND_CHANNELS = 3;

    /** 消息 id；有值则优选将某条消息设置为成员公告 */
    @JsonProperty("message_id")
    private String messageId;

    /** 子频道 id，message_id 有值则为必填 */
    @JsonProperty("channel_id")
    private String channelId;

    /** 公告类别 0:成员公告，1:欢迎公告，默认为成员公告 */
    @JsonProperty("announces_type")
    private Integer announcesType;

    /** 推荐子频道列表，会一次全部替换推荐子频道列表 */
    @JsonProperty("recommend_channels")
    private List<RecommendChannel> recommendChannels;

    /** 消息类型的频道公告（只能创建成员公告类型），channel_id 必填。 */
    public static GuildAnnouncementRequest message(String channelId, String messageId) {
        return new GuildAnnouncementRequest()
                .setChannelId(requireNotBlank(channelId, "channelId"))
                .setMessageId(requireNotBlank(messageId, "messageId"));
    }

    /**
     * 推荐子频道类型的频道公告：官方要求 message_id 置空，并设置 announces_type 与 recommend_channels（一次全部替换）。
     *
     * @param announcesType      公告类别，官方示例传 1
     * @param recommendChannels  推荐子频道列表，官方上限 3 条
     */
    public static GuildAnnouncementRequest recommendChannels(Integer announcesType, List<RecommendChannel> recommendChannels) {
        if (recommendChannels == null || recommendChannels.isEmpty()) {
            throw new IllegalArgumentException("recommendChannels 不能为空");
        }
        if (recommendChannels.size() > MAX_RECOMMEND_CHANNELS) {
            throw new IllegalArgumentException("同频道内推荐子频道最多只能创建 " + MAX_RECOMMEND_CHANNELS + " 条");
        }
        return new GuildAnnouncementRequest().setAnnouncesType(announcesType).setRecommendChannels(recommendChannels);
    }

    private static String requireNotBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    public String getMessageId() {
        return messageId;
    }

    public GuildAnnouncementRequest setMessageId(String messageId) {
        this.messageId = messageId;
        return this;
    }

    public String getChannelId() {
        return channelId;
    }

    public GuildAnnouncementRequest setChannelId(String channelId) {
        this.channelId = channelId;
        return this;
    }

    public Integer getAnnouncesType() {
        return announcesType;
    }

    public GuildAnnouncementRequest setAnnouncesType(Integer announcesType) {
        this.announcesType = announcesType;
        return this;
    }

    public List<RecommendChannel> getRecommendChannels() {
        return recommendChannels;
    }

    public GuildAnnouncementRequest setRecommendChannels(List<RecommendChannel> recommendChannels) {
        this.recommendChannels = recommendChannels;
        return this;
    }

    /**
     * 推荐子频道元素（官方 RecommendChannel 对象），字段取自官方请求示例。
     * 完整定义见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/announces/model.html#RecommendChannel">RecommendChannel 模型页</a>。
     */
    public static class RecommendChannel {

        @JsonProperty("channel_id")
        private String channelId;

        /** 推荐语 */
        @JsonProperty("introduce")
        private String introduce;

        public RecommendChannel() {
        }

        public RecommendChannel(String channelId, String introduce) {
            this.channelId = channelId;
            this.introduce = introduce;
        }

        public String getChannelId() {
            return channelId;
        }

        public RecommendChannel setChannelId(String channelId) {
            this.channelId = channelId;
            return this;
        }

        public String getIntroduce() {
            return introduce;
        }

        public RecommendChannel setIntroduce(String introduce) {
            this.introduce = introduce;
            return this;
        }
    }
}
