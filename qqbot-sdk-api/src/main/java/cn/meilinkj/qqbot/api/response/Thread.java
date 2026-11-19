package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 论坛帖子对象 Thread（话题频道内发表的主帖称为主题），官方论坛模型。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/model.html">论坛模型</a>
 *
 * <p>「获取帖子列表」的 threads 数组项与「获取帖子详情」响应中的 thread 字段均为本结构。
 * 注意类名与 {@code java.lang.Thread} 同名（沿用官方模型名），跨包使用时请写全限定名或注意导入顺序。</p>
 */
public class Thread {

    /** 频道 ID */
    @JsonProperty("guild_id")
    private String guildId;

    /** 子频道 ID */
    @JsonProperty("channel_id")
    private String channelId;

    /** 作者 ID */
    @JsonProperty("author_id")
    private String authorId;

    /** 主帖内容 */
    @JsonProperty("thread_info")
    private ThreadInfo threadInfo;

    public String getGuildId() {
        return guildId;
    }

    public String getChannelId() {
        return channelId;
    }

    public String getAuthorId() {
        return authorId;
    }

    public ThreadInfo getThreadInfo() {
        return threadInfo;
    }
}
