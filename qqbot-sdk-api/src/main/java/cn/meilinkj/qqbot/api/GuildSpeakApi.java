package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.GuildMuteRequest;
import cn.meilinkj.qqbot.api.response.GuildMessageSetting;
import cn.meilinkj.qqbot.api.response.GuildMuteResult;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 频道发言管理接口，对齐官方「服务端接口/频道管理/发言管理」全部 4 个端点。
 *
 * <p>禁言类接口成功返回 HTTP 204（无响应体），批量禁言成功返回 200 且带 {@code user_ids}；
 * 时长字段一律为 string 秒数，解除禁言传字符串 {@code "0"}（见 {@link GuildMuteRequest#UNMUTE}）。
 * 官方本页未标注频控。</p>
 *
 * <ul>
 *   <li>获取频道消息频率设置详情：GET /guilds/{guild_id}/message/setting
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/setting/message_setting.html">文档</a></li>
 *   <li>频道全员禁言：PATCH /guilds/{guild_id}/mute（不带 user_ids）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/patch_guild_mute.html">文档</a></li>
 *   <li>频道指定成员禁言：PATCH /guilds/{guild_id}/members/{user_id}/mute
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/patch_guild_member_mute.html">文档</a></li>
 *   <li>频道批量成员禁言：PATCH /guilds/{guild_id}/mute（带 user_ids，与全员禁言同路径，靠请求体区分）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/patch_guild_mute_multi_member.html">文档</a></li>
 * </ul>
 *
 * <p>群聊体系的成员禁言见 {@link GroupManageApi#setGroupMute}，与本类无关。</p>
 */
public class GuildSpeakApi {

    private final HttpApiClient http;

    public GuildSpeakApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：GET /guilds/{guild_id}/message/setting（获取频道消息频率的设置详情），用于获取机器人在频道内的消息频率设置。
     */
    public GuildMessageSetting getMessageSetting(String guildId) {
        return http.get(messageSettingPath(guildId), GuildMessageSetting.class);
    }

    /** 官方：GET /guilds/{guild_id}/message/setting（获取频道消息频率的设置详情）异步版。 */
    public CompletableFuture<GuildMessageSetting> getMessageSettingAsync(String guildId) {
        return http.getAsync(messageSettingPath(guildId), GuildMessageSetting.class);
    }

    /**
     * 官方：PATCH /guilds/{guild_id}/mute（频道全员禁言），将频道的全体成员（非管理员）禁言；成功 204 无响应体。
     * 需 token 对应用户具备管理员权限，如果是机器人要求被添加为管理员。
     *
     * <p>请求体不得带 {@code user_ids}（带了即为批量禁言语义，请用 {@link #muteMembers}）；
     * 解除全员禁言传 {@link GuildMuteRequest#unmute()}。</p>
     */
    public void muteAll(String guildId, GuildMuteRequest request) {
        http.patch(mutePath(guildId), requireMuteRequest(request, false), Void.class);
    }

    /** 官方：PATCH /guilds/{guild_id}/mute（频道全员禁言）异步版。 */
    public CompletableFuture<Void> muteAllAsync(String guildId, GuildMuteRequest request) {
        return http.patchAsync(mutePath(guildId), requireMuteRequest(request, false), Void.class);
    }

    /**
     * 官方：PATCH /guilds/{guild_id}/members/{user_id}/mute（频道指定成员禁言），禁言频道下的成员 user_id；成功 204 无响应体。
     * 需 token 对应用户具备管理员权限，如果是机器人要求被添加为管理员。
     *
     * <p>请求体字段与全员禁言完全一致（mute_end_timestamp / mute_seconds，二选一，同赋值以 mute_end_timestamp 为准）；
     * 解除指定成员禁言传 {@link GuildMuteRequest#unmute()}。</p>
     */
    public void muteMember(String guildId, String userId, GuildMuteRequest request) {
        http.patch(memberMutePath(guildId, userId), requireMuteRequest(request, false), Void.class);
    }

    /** 官方：PATCH /guilds/{guild_id}/members/{user_id}/mute（频道指定成员禁言）异步版。 */
    public CompletableFuture<Void> muteMemberAsync(String guildId, String userId, GuildMuteRequest request) {
        return http.patchAsync(memberMutePath(guildId, userId), requireMuteRequest(request, false), Void.class);
    }

    /**
     * 官方：PATCH /guilds/{guild_id}/mute（频道批量成员禁言），将频道的指定批量成员（非管理员）禁言；
     * 与全员禁言同路径，靠请求体中的 {@code user_ids} 区分。需 token 对应机器人被添加为管理员。
     *
     * <p>成功返回 HTTP 200 及设置成功的成员 {@code user_ids}（官方示例可能只回显部分 id）；
     * 批量解除禁言同样把时长字段传字符串 {@code "0"} 并带上需解除的成员 {@code user_ids}。官方未标注批量数量上限。</p>
     *
     * @return 设置成功的成员 user_id 列表包装对象
     */
    public GuildMuteResult muteMembers(String guildId, GuildMuteRequest request) {
        return http.patch(mutePath(guildId), requireMuteRequest(request, true), GuildMuteResult.class);
    }

    /** 官方：PATCH /guilds/{guild_id}/mute（频道批量成员禁言）异步版。 */
    public CompletableFuture<GuildMuteResult> muteMembersAsync(String guildId, GuildMuteRequest request) {
        return http.patchAsync(mutePath(guildId), requireMuteRequest(request, true), GuildMuteResult.class);
    }

    /**
     * 校验请求体：官方 mute_end_timestamp 与 mute_seconds 二选一必填；
     * requireUserIds 为 true（批量禁言）时 user_ids 必须非空，为 false（全员/指定成员禁言）时不得携带 user_ids。
     */
    private static GuildMuteRequest requireMuteRequest(GuildMuteRequest request, boolean requireUserIds) {
        Objects.requireNonNull(request, "request 不能为空");
        if (!request.hasMuteField()) {
            throw new IllegalArgumentException("muteEndTimestamp 与 muteSeconds 二选一必填（解除禁言传字符串 \"0\"）");
        }
        List<String> userIds = request.getUserIds();
        boolean hasUserIds = userIds != null && !userIds.isEmpty();
        if (requireUserIds && !hasUserIds) {
            throw new IllegalArgumentException("批量禁言必须提供 user_ids；全员禁言请使用 muteAll");
        }
        if (!requireUserIds && hasUserIds) {
            throw new IllegalArgumentException("本接口不携带 user_ids；批量禁言请使用 muteMembers");
        }
        return request;
    }

    private static String messageSettingPath(String guildId) {
        return guildPath(guildId) + "/message/setting";
    }

    private static String mutePath(String guildId) {
        return guildPath(guildId) + "/mute";
    }

    private static String memberMutePath(String guildId, String userId) {
        return guildPath(guildId) + "/members/" + requireNotBlank(userId, "userId") + "/mute";
    }

    private static String guildPath(String guildId) {
        return "/guilds/" + requireNotBlank(guildId, "guildId");
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
