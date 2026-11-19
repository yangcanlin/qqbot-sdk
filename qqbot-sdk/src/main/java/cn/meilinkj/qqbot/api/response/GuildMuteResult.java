package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 频道批量成员禁言的成功结果（官方：HTTP 200，返回设置成功的成员 {@code user_ids}）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/patch_guild_mute_multi_member.html">频道批量成员禁言</a>
 *
 * <p>注意：与全员禁言/指定成员禁言（204 无响应体）不同，批量禁言成功返回 200 且带响应体；
 * 官方示例中请求 2 个 id、响应只回显 1 个，故需按列表解析实际成功的成员。</p>
 */
public class GuildMuteResult {

    /** 本次设置成功的成员 user_id 列表 */
    @JsonProperty("user_ids")
    private List<String> userIds;

    public List<String> getUserIds() {
        return userIds;
    }
}
