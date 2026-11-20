package cn.meilinkj.qqbot.core.event.guild;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.event.BotEvent;

/**
 * 开放论坛事件对象 OpenForumEvent，官方对主题/帖子/回复的 7 个事件给出同一结构，
 * 具体动作由 Payload 外层 {@code t}（{@link #getEventType()}）区分：
 * OPEN_FORUM_THREAD_CREATE / UPDATE / DELETE、OPEN_FORUM_POST_CREATE / DELETE、OPEN_FORUM_REPLY_CREATE / DELETE。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/open_forum.html">开放论坛事件对象</a>
 *
 * <p>官方事件页标注 intents 名称为 OPEN_FORUM_EVENT，但「事件订阅 Intents」清单未公开其位移值，
 * 因此本 SDK 不在 {@code Intents} 枚举里凭空补位；订阅时请按平台授予的掩码用
 * {@code QQBotConfig.builder(...).intents(long)} 传入。</p>
 */
public class OpenForumEvent extends BotEvent {

    @JsonProperty("guild_id")
    private String guildId;

    @JsonProperty("channel_id")
    private String channelId;

    /** 操作人 ID */
    @JsonProperty("author_id")
    private String authorId;

    public String getGuildId() {
        return guildId;
    }

    public OpenForumEvent setGuildId(String guildId) {
        this.guildId = guildId;
        return this;
    }

    public String getChannelId() {
        return channelId;
    }

    public OpenForumEvent setChannelId(String channelId) {
        this.channelId = channelId;
        return this;
    }

    public String getAuthorId() {
        return authorId;
    }

    public OpenForumEvent setAuthorId(String authorId) {
        this.authorId = authorId;
        return this;
    }
}
