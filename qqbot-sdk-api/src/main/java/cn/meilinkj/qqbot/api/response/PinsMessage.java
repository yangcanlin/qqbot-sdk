package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 精华消息对象（官方 PinsMessage 对象），添加/获取精华消息的响应体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/pins/put_pins_message.html">添加精华消息</a>、
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/pins/get_pins_message.html">获取精华消息</a>
 *
 * <p>{@code message_ids} 为当前请求后子频道内所有精华消息 message_id 数组；
 * 完整定义以官方 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/pins/model.html#PinsMessage">PinsMessage 模型页</a>为准。</p>
 */
public class PinsMessage {

    /** 频道 id */
    @JsonProperty("guild_id")
    private String guildId;

    /** 子频道 id */
    @JsonProperty("channel_id")
    private String channelId;

    /** 当前子频道内全部精华消息 id 列表 */
    @JsonProperty("message_ids")
    private List<String> messageIds;

    public String getGuildId() {
        return guildId;
    }

    public String getChannelId() {
        return channelId;
    }

    public List<String> getMessageIds() {
        return messageIds;
    }
}
