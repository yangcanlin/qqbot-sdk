package cn.meilinkj.qqbot.core.event.guild;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.event.BotEvent;

/**
 * 音视频/直播子频道成员进出事件，进出两个事件共用同一结构，
 * 由 Payload 外层 {@code t}（{@link #getEventType()}）区分 AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER / _EXIT。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/audio_or_live_channel_member.html">音视频/直播子频道成员进出事件</a>
 *
 * <p>官方事件页未给出该事件的 intents 名称与位移值，故本 SDK 不在 {@code Intents} 枚举里补位；
 * 若平台已授予该事件权限，请按授予的掩码用 {@code QQBotConfig.builder(...).intents(long)} 订阅。</p>
 */
public class AudioOrLiveChannelMemberEvent extends BotEvent {

    @JsonProperty("guild_id")
    private String guildId;

    @JsonProperty("channel_id")
    private String channelId;

    /** 子频道类型：2=音视频子频道，5=直播子频道 */
    @JsonProperty("channel_type")
    private Integer channelType;

    /** 进出的用户 ID */
    @JsonProperty("user_id")
    private String userId;

    public String getGuildId() {
        return guildId;
    }

    public AudioOrLiveChannelMemberEvent setGuildId(String guildId) {
        this.guildId = guildId;
        return this;
    }

    public String getChannelId() {
        return channelId;
    }

    public AudioOrLiveChannelMemberEvent setChannelId(String channelId) {
        this.channelId = channelId;
        return this;
    }

    public Integer getChannelType() {
        return channelType;
    }

    public AudioOrLiveChannelMemberEvent setChannelType(Integer channelType) {
        this.channelType = channelType;
        return this;
    }

    public String getUserId() {
        return userId;
    }

    public AudioOrLiveChannelMemberEvent setUserId(String userId) {
        this.userId = userId;
        return this;
    }
}
