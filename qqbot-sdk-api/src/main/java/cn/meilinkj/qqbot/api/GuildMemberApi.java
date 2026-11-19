package cn.meilinkj.qqbot.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import cn.meilinkj.qqbot.api.request.GuildMemberDeleteRequest;
import cn.meilinkj.qqbot.core.model.channel.Member;
import cn.meilinkj.qqbot.api.response.Page;
import cn.meilinkj.qqbot.api.support.Paging;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import cn.meilinkj.qqbot.core.util.JsonUtil;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 频道成员接口，对齐官方「服务端接口/频道管理/频道成员」小节全部 5 个端点（官方页未标注频控）。
 *
 * <p>注意：「获取频道成员列表」「获取频道身份组成员列表」「删除频道成员」三个接口公域机器人暂不支持申请，
 * 仅私域机器人可用（选择私域机器人后默认开通）；开通后需先将机器人从频道移除再重新添加方可生效。</p>
 *
 * <ul>
 *   <li>获取子频道在线成员数：GET /channels/{channel_id}/online_nums
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/get_online_nums.html">文档</a></li>
 *   <li>获取频道成员列表：GET /guilds/{guild_id}/members（after 游标分页）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/member/get_members.html">文档</a></li>
 *   <li>获取频道身份组成员列表：GET /guilds/{guild_id}/roles/{role_id}/members（start_index/next 游标分页）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/member/get_role_members.html">文档</a></li>
 *   <li>获取频道成员详情：GET /guilds/{guild_id}/members/{user_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/member/get_member.html">文档</a></li>
 *   <li>删除频道成员：DELETE /guilds/{guild_id}/members/{user_id}（成功 204 无响应体）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/member/delete_member.html">文档</a></li>
 * </ul>
 *
 * <p>两套分页方式不同：成员列表用 after（上次回包最后一个 member 的 user id，首次填 "0"，回包为空即结束，
 * 翻页过程中可能重复返回上次的成员，调用方需自行按 user id 去重）；身份组成员列表用 start_index
 * （填入上次回包的 next，"0" 表示首页），见 {@link #getGuildRoleMembers}。</p>
 */
public class GuildMemberApi {

    /** 官方分页大小 limit 上限（1-400） */
    public static final int MAX_LIMIT = 400;

    private final HttpApiClient http;

    public GuildMemberApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：GET /channels/{channel_id}/online_nums（获取子频道在线成员数，音视频/直播子频道可用）。
     * 官方说明成功返回空对象、示例含 online_nums 字段，故响应无该字段时返回 null。
     */
    public Integer getChannelOnlineNums(String channelId) {
        JsonNode node = http.get(onlineNumsPath(channelId), JsonNode.class);
        return toOnlineNums(node);
    }

    /** 官方：GET /channels/{channel_id}/online_nums（获取子频道在线成员数）异步版。 */
    public CompletableFuture<Integer> getChannelOnlineNumsAsync(String channelId) {
        return http.getAsync(onlineNumsPath(channelId), JsonNode.class).thenApply(GuildMemberApi::toOnlineNums);
    }

    /** 官方：GET /guilds/{guild_id}/members（获取频道成员列表）首页（after=0，limit 用服务端默认值）。 */
    public List<Member> getGuildMembers(String guildId) {
        return getGuildMembers(guildId, null, null);
    }

    /**
     * 官方：GET /guilds/{guild_id}/members（获取频道成员列表），after 游标分页、响应为 Member 数组根。
     *
     * @param after 上一次回包中最后一个 member 的 user id，第一次请求填 "0"（传 null 省略该参数）
     * @param limit 分页大小 1~400，与返回数量不一定相等；传 null 用服务端默认值
     */
    public List<Member> getGuildMembers(String guildId, String after, Integer limit) {
        checkLimit(limit);
        StringBuilder query = Paging.query();
        Paging.add(query, "after", after);
        Paging.add(query, "limit", limit == null ? null : String.valueOf(limit));
        JsonNode node = http.get(membersPath(guildId) + query, JsonNode.class);
        return toMembers(node);
    }

    /** 官方：GET /guilds/{guild_id}/members（获取频道成员列表）异步版。 */
    public CompletableFuture<List<Member>> getGuildMembersAsync(String guildId, String after, Integer limit) {
        checkLimit(limit);
        StringBuilder query = Paging.query();
        Paging.add(query, "after", after);
        Paging.add(query, "limit", limit == null ? null : String.valueOf(limit));
        return http.getAsync(membersPath(guildId) + query, JsonNode.class).thenApply(GuildMemberApi::toMembers);
    }

    /** 官方：GET /guilds/{guild_id}/roles/{role_id}/members（获取频道身份组成员列表）首页（start_index=0）。 */
    public Page<Member> getGuildRoleMembers(String guildId, String roleId) {
        return getGuildRoleMembers(guildId, roleId, null, null);
    }

    /**
     * 官方：GET /guilds/{guild_id}/roles/{role_id}/members（获取频道身份组成员列表），start_index/next 游标分页。
     * 下一页游标取 {@link Page#getNextCursor()}（响应 next 字段）回填 startIndex；特定管理身份组下的成员可能一次性全部返回。
     *
     * @param startIndex 将上一次回包中的 next 填入，第一次请求填 "0"（传 null 省略该参数）
     * @param limit      分页大小 1~400，与返回数量不一定相等；传 null 用服务端默认值
     */
    public Page<Member> getGuildRoleMembers(String guildId, String roleId, String startIndex, Integer limit) {
        checkLimit(limit);
        StringBuilder query = Paging.query();
        Paging.add(query, "start_index", startIndex);
        Paging.add(query, "limit", limit == null ? null : String.valueOf(limit));
        JsonNode node = http.get(guildRoleMembersPath(guildId, roleId) + query, JsonNode.class);
        return toRoleMembersPage(node);
    }

    /** 官方：GET /guilds/{guild_id}/roles/{role_id}/members（获取频道身份组成员列表）异步版。 */
    public CompletableFuture<Page<Member>> getGuildRoleMembersAsync(String guildId, String roleId,
                                                                    String startIndex, Integer limit) {
        checkLimit(limit);
        StringBuilder query = Paging.query();
        Paging.add(query, "start_index", startIndex);
        Paging.add(query, "limit", limit == null ? null : String.valueOf(limit));
        return http.getAsync(guildRoleMembersPath(guildId, roleId) + query, JsonNode.class)
                .thenApply(GuildMemberApi::toRoleMembersPage);
    }

    /** 官方：GET /guilds/{guild_id}/members/{user_id}（获取频道成员详情）。 */
    public Member getGuildMember(String guildId, String userId) {
        return http.get(memberPath(guildId, userId), Member.class);
    }

    /** 官方：GET /guilds/{guild_id}/members/{user_id}（获取频道成员详情）异步版。 */
    public CompletableFuture<Member> getGuildMemberAsync(String guildId, String userId) {
        return http.getAsync(memberPath(guildId, userId), Member.class);
    }

    /** 官方：DELETE /guilds/{guild_id}/members/{user_id}（删除频道成员）不带请求体，成功 204 无响应体。 */
    public void deleteGuildMember(String guildId, String userId) {
        deleteGuildMember(guildId, userId, null);
    }

    /**
     * 官方：DELETE /guilds/{guild_id}/members/{user_id}（删除频道成员），成功 204 无响应体，操作成功触发「频道成员删除事件」。
     * 需 token 对应用户具备踢人权限（机器人需被添加为管理员）；无法移除身份为管理员的成员。
     *
     * @param request 可选：加黑名单/顺带撤回消息，传 null 不发请求体
     */
    public void deleteGuildMember(String guildId, String userId, GuildMemberDeleteRequest request) {
        http.executeRaw("DELETE", memberPath(guildId, userId), request);
    }

    /**
     * 官方：DELETE /guilds/{guild_id}/members/{user_id}（删除频道成员）异步版。
     * HttpApiClient 暂无带请求体的异步 DELETE，这里用公共线程池包装同步调用。
     */
    public CompletableFuture<Void> deleteGuildMemberAsync(String guildId, String userId,
                                                          GuildMemberDeleteRequest request) {
        String path = memberPath(guildId, userId);
        return CompletableFuture.runAsync(() -> http.executeRaw("DELETE", path, request));
    }

    private static String onlineNumsPath(String channelId) {
        return "/channels/" + requireNotBlank(channelId, "channelId") + "/online_nums";
    }

    private static String membersPath(String guildId) {
        return "/guilds/" + requireNotBlank(guildId, "guildId") + "/members";
    }

    private static String memberPath(String guildId, String userId) {
        return membersPath(guildId) + "/" + requireNotBlank(userId, "userId");
    }

    private static String guildRoleMembersPath(String guildId, String roleId) {
        return "/guilds/" + requireNotBlank(guildId, "guildId")
                + "/roles/" + requireNotBlank(roleId, "roleId") + "/members";
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    private static void checkLimit(Integer limit) {
        if (limit != null && (limit < 1 || limit > MAX_LIMIT)) {
            throw new IllegalArgumentException("limit 取值范围为 1~" + MAX_LIMIT);
        }
    }

    private static Integer toOnlineNums(JsonNode node) {
        if (node == null || !node.path("online_nums").isNumber()) {
            return null;
        }
        return node.get("online_nums").asInt();
    }

    /** 频道成员列表接口响应为数组根；空回包表示游标拉取结束。 */
    private static List<Member> toMembers(JsonNode node) {
        if (node == null || node.isNull() || !node.isArray()) {
            return Collections.emptyList();
        }
        return JsonUtil.mapper().convertValue(node, new TypeReference<List<Member>>() {
        });
    }

    /** 身份组成员列表接口响应为 {data:[Member...], next:"游标"}。 */
    private static Page<Member> toRoleMembersPage(JsonNode node) {
        if (node == null || node.isNull()) {
            return new Page<>(Collections.emptyList(), null);
        }
        JsonNode items = node.path("data");
        List<Member> members = items.isArray()
                ? JsonUtil.mapper().convertValue(items, new TypeReference<List<Member>>() {
        })
                : Collections.emptyList();
        String next = node.hasNonNull("next") ? node.get("next").asText() : null;
        return new Page<>(members, next);
    }
}
