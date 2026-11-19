package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.GuildMemberRoleRequest;
import cn.meilinkj.qqbot.api.request.GuildRoleRequest;
import cn.meilinkj.qqbot.api.response.GuildRoles;
import cn.meilinkj.qqbot.api.response.RoleCreateResult;
import cn.meilinkj.qqbot.api.response.RoleUpdateResult;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 频道身份组接口，对齐官方「服务端接口/频道管理/身份组与权限/频道身份组相关」小节全部 6 个端点（官方页未标注频控）。
 *
 * <p>增/删身份组成员（给用户加/移除身份组）成功均返回 204 无响应体；
 * 当身份组是「5-子频道管理员」时须通过 {@link GuildMemberRoleRequest#ofChannel(String)} 指定具体子频道，
 * 身份组 ID 默认值见 {@link cn.meilinkj.qqbot.api.response.Role#DEFAULT_ROLE_EVERYONE} 等常量。</p>
 *
 * <ul>
 *   <li>获取频道身份组列表：GET /guilds/{guild_id}/roles
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/get_guild_roles.html">文档</a></li>
 *   <li>创建频道身份组：POST /guilds/{guild_id}/roles
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/post_guild_role.html">文档</a></li>
 *   <li>修改频道身份组：PATCH /guilds/{guild_id}/roles/{role_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/patch_guild_role.html">文档</a></li>
 *   <li>删除频道身份组：DELETE /guilds/{guild_id}/roles/{role_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/delete_guild_role.html">文档</a></li>
 *   <li>创建频道身份组成员：PUT /guilds/{guild_id}/members/{user_id}/roles/{role_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/put_guild_member_role.html">文档</a></li>
 *   <li>删除频道身份组成员：DELETE /guilds/{guild_id}/members/{user_id}/roles/{role_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/delete_guild_member_role.html">文档</a></li>
 * </ul>
 *
 * <p>创建/修改/删除身份组及增删组成员均要求 token 对应用户具备相应身份组管理权限；如果是机器人，要求被添加为管理员。</p>
 */
public class GuildRoleApi {

    private final HttpApiClient http;

    public GuildRoleApi(HttpApiClient http) {
        this.http = http;
    }

    /** 官方：GET /guilds/{guild_id}/roles（获取频道身份组列表），一次返回全部，无分页参数。 */
    public GuildRoles getGuildRoles(String guildId) {
        return http.get(rolesPath(guildId), GuildRoles.class);
    }

    /** 官方：GET /guilds/{guild_id}/roles（获取频道身份组列表）异步版。 */
    public CompletableFuture<GuildRoles> getGuildRolesAsync(String guildId) {
        return http.getAsync(rolesPath(guildId), GuildRoles.class);
    }

    /**
     * 官方：POST /guilds/{guild_id}/roles（创建频道身份组）。
     * name/color/hoist 均非必填但至少传一个，默认为空或 0；color 为 ARGB HEX 转十进制的数值。
     */
    public RoleCreateResult createGuildRole(String guildId, GuildRoleRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.post(rolesPath(guildId), request, RoleCreateResult.class);
    }

    /** 官方：POST /guilds/{guild_id}/roles（创建频道身份组）异步版。 */
    public CompletableFuture<RoleCreateResult> createGuildRoleAsync(String guildId, GuildRoleRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.postAsync(rolesPath(guildId), request, RoleCreateResult.class);
    }

    /**
     * 官方：PATCH /guilds/{guild_id}/roles/{role_id}（修改频道身份组）。
     * 只修改传入的字段，不传的字段默认不修改，至少要传一个参数。
     */
    public RoleUpdateResult updateGuildRole(String guildId, String roleId, GuildRoleRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.patch(rolePath(guildId, roleId), request, RoleUpdateResult.class);
    }

    /** 官方：PATCH /guilds/{guild_id}/roles/{role_id}（修改频道身份组）异步版。 */
    public CompletableFuture<RoleUpdateResult> updateGuildRoleAsync(String guildId, String roleId,
                                                                    GuildRoleRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.patchAsync(rolePath(guildId, roleId), request, RoleUpdateResult.class);
    }

    /** 官方：DELETE /guilds/{guild_id}/roles/{role_id}（删除频道身份组），无请求体，成功 204 无响应体。 */
    public void deleteGuildRole(String guildId, String roleId) {
        http.delete(rolePath(guildId, roleId));
    }

    /** 官方：DELETE /guilds/{guild_id}/roles/{role_id}（删除频道身份组）异步版。 */
    public CompletableFuture<Void> deleteGuildRoleAsync(String guildId, String roleId) {
        return http.deleteAsync(rolePath(guildId, roleId));
    }

    /** 官方：PUT /guilds/{guild_id}/members/{user_id}/roles/{role_id}（创建频道身份组成员）不带 channel，成功 204。 */
    public void addRoleMember(String guildId, String userId, String roleId) {
        http.put(memberRolePath(guildId, userId, roleId), new GuildMemberRoleRequest());
    }

    /**
     * 官方：PUT /guilds/{guild_id}/members/{user_id}/roles/{role_id}（给用户增加身份组），成功 204 无响应体。
     *
     * @param request 可选：身份组为「5-子频道管理员」时须用 {@link GuildMemberRoleRequest#ofChannel(String)} 指定子频道
     */
    public void addRoleMember(String guildId, String userId, String roleId, GuildMemberRoleRequest request) {
        http.put(memberRolePath(guildId, userId, roleId),
                request == null ? new GuildMemberRoleRequest() : request);
    }

    /** 官方：PUT /guilds/{guild_id}/members/{user_id}/roles/{role_id}（给用户增加身份组）异步版。 */
    public CompletableFuture<Void> addRoleMemberAsync(String guildId, String userId, String roleId,
                                                      GuildMemberRoleRequest request) {
        return http.putAsync(memberRolePath(guildId, userId, roleId),
                request == null ? new GuildMemberRoleRequest() : request);
    }

    /** 官方：DELETE /guilds/{guild_id}/members/{user_id}/roles/{role_id}（移除用户身份组）不带 channel，成功 204。 */
    public void removeRoleMember(String guildId, String userId, String roleId) {
        removeRoleMember(guildId, userId, roleId, null);
    }

    /**
     * 官方：DELETE /guilds/{guild_id}/members/{user_id}/roles/{role_id}（给用户移除身份组），成功 204 无响应体。
     *
     * @param request 可选：身份组为「5-子频道管理员」时须用 {@link GuildMemberRoleRequest#ofChannel(String)} 指定子频道，
     *                传 null 不发请求体
     */
    public void removeRoleMember(String guildId, String userId, String roleId, GuildMemberRoleRequest request) {
        http.executeRaw("DELETE", memberRolePath(guildId, userId, roleId), request);
    }

    /**
     * 官方：DELETE /guilds/{guild_id}/members/{user_id}/roles/{role_id}（给用户移除身份组）异步版。
     * HttpApiClient 暂无带请求体的异步 DELETE，这里用公共线程池包装同步调用。
     */
    public CompletableFuture<Void> removeRoleMemberAsync(String guildId, String userId, String roleId,
                                                         GuildMemberRoleRequest request) {
        String path = memberRolePath(guildId, userId, roleId);
        return CompletableFuture.runAsync(() -> http.executeRaw("DELETE", path, request));
    }

    private static String rolesPath(String guildId) {
        return "/guilds/" + requireNotBlank(guildId, "guildId") + "/roles";
    }

    private static String rolePath(String guildId, String roleId) {
        return rolesPath(guildId) + "/" + requireNotBlank(roleId, "roleId");
    }

    private static String memberRolePath(String guildId, String userId, String roleId) {
        return "/guilds/" + requireNotBlank(guildId, "guildId")
                + "/members/" + requireNotBlank(userId, "userId")
                + "/roles/" + requireNotBlank(roleId, "roleId");
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
