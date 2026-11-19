package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 频道禁言请求体（全员禁言 / 指定成员禁言 / 批量成员禁言共用）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/patch_guild_mute.html">频道全员禁言</a>、
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/patch_guild_member_mute.html">频道指定成员禁言</a>、
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/patch_guild_mute_multi_member.html">频道批量成员禁言</a>
 *
 * <p>官方字段类型均为 string（含秒数），单位秒；两个时长字段二选一，同时赋值以 {@code mute_end_timestamp} 为准；
 * 解除禁言把任一时长字段传字符串 {@code "0"} 即可（见 {@link #UNMUTE}）。</p>
 *
 * <p>注意：本类属于频道（guild）体系，与群聊禁言用的 {@link MuteSettingRequest} 无关，不可混用。</p>
 */
public class GuildMuteRequest {

    /** 解除禁言时官方要求传入的字符串值 */
    public static final String UNMUTE = "0";

    /** 禁言到期时间戳，绝对时间戳，单位：秒（与 mute_seconds 同时赋值时以本字段为准） */
    @JsonProperty("mute_end_timestamp")
    private String muteEndTimestamp;

    /** 禁言多少秒，单位：秒（两个字段二选一） */
    @JsonProperty("mute_seconds")
    private String muteSeconds;

    /** 批量禁言成员的 user_id 列表；不传该字段即为全员禁言 */
    @JsonProperty("user_ids")
    private List<String> userIds;

    /** 按秒数禁言（mute_seconds）。 */
    public static GuildMuteRequest muteSeconds(String seconds) {
        return new GuildMuteRequest().setMuteSeconds(requireValue(seconds, "seconds"));
    }

    /** 禁言到绝对时间戳（mute_end_timestamp，单位：秒）。 */
    public static GuildMuteRequest muteUntil(String endTimestamp) {
        return new GuildMuteRequest().setMuteEndTimestamp(requireValue(endTimestamp, "endTimestamp"));
    }

    /** 解除禁言：官方要求将 mute_seconds 传字符串 '0'。 */
    public static GuildMuteRequest unmute() {
        return muteSeconds(UNMUTE);
    }

    private static String requireValue(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空（解除禁言请传字符串 \"0\"）");
        }
        return value;
    }

    /** 官方两个时长字段二选一，都未设置时请求无意义。 */
    public boolean hasMuteField() {
        return muteEndTimestamp != null || muteSeconds != null;
    }

    public String getMuteEndTimestamp() {
        return muteEndTimestamp;
    }

    public GuildMuteRequest setMuteEndTimestamp(String muteEndTimestamp) {
        this.muteEndTimestamp = muteEndTimestamp;
        return this;
    }

    public String getMuteSeconds() {
        return muteSeconds;
    }

    public GuildMuteRequest setMuteSeconds(String muteSeconds) {
        this.muteSeconds = muteSeconds;
        return this;
    }

    public List<String> getUserIds() {
        return userIds;
    }

    /** 批量禁言时设置成员 user_id 列表；全员禁言请勿设置。 */
    public GuildMuteRequest setUserIds(List<String> userIds) {
        this.userIds = userIds;
        return this;
    }
}
