package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.ChannelPermissionUpdateRequest;
import cn.meilinkj.qqbot.api.response.ChannelPermissions;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 子频道权限接口，对齐官方「服务端接口/频道管理/身份组与权限/子频道权限相关」小节全部 4 个端点（官方页未标注频控）。
 *
 * <p>权限使用位图表示，传递时序列化为十进制数值字符串（如 0x6FFF 序列化为 "28671"）：
 * 可查看子频道 1&lt;&lt;0、可管理子频道 1&lt;&lt;1、可发言子频道 1&lt;&lt;2。
 * 用户最终生效权限 = 个人权限 ∪ 身份组权限。</p>
 *
 * <p>修改接口的 add/remove 分别表示授予/删除的权限位，同一位都为 1 时表现为删除；
 * 两个修改接口均不支持修改「可管理子频道」权限。要求操作人具有管理子频道的权限，
 * 如果是机器人，则需要将机器人设置为管理员。</p>
 *
 * <ul>
 *   <li>获取子频道用户权限：GET /channels/{channel_id}/members/{user_id}/permissions
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/channel_permissions/get_channel_permissions.html">文档</a></li>
 *   <li>修改子频道用户权限：PUT /channels/{channel_id}/members/{user_id}/permissions（成功 204）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/channel_permissions/put_channel_permissions.html">文档</a></li>
 *   <li>获取子频道身份组权限：GET /channels/{channel_id}/roles/{role_id}/permissions
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/channel_permissions/get_channel_roles_permissions.html">文档</a></li>
 *   <li>修改子频道身份组权限：PUT /channels/{channel_id}/roles/{role_id}/permissions（成功 204）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/channel_permissions/put_channel_roles_permissions.html">文档</a></li>
 * </ul>
 */
public class ChannelPermissionApi {

    /** 可查看子频道（0x01） */
    public static final long PERMISSION_VIEW = 1L << 0;
    /** 可管理子频道（0x02，创建者/管理员/子频道管理员自带，修改接口不支持操作该位） */
    public static final long PERMISSION_MANAGE = 1L << 1;
    /** 可发言子频道（0x04） */
    public static final long PERMISSION_SPEAK = 1L << 2;

    private final HttpApiClient http;

    public ChannelPermissionApi(HttpApiClient http) {
        this.http = http;
    }

    /** 官方：GET /channels/{channel_id}/members/{user_id}/permissions（获取子频道用户权限）。 */
    public ChannelPermissions getUserPermissions(String channelId, String userId) {
        return http.get(userPermissionsPath(channelId, userId), ChannelPermissions.class);
    }

    /** 官方：GET /channels/{channel_id}/members/{user_id}/permissions（获取子频道用户权限）异步版。 */
    public CompletableFuture<ChannelPermissions> getUserPermissionsAsync(String channelId, String userId) {
        return http.getAsync(userPermissionsPath(channelId, userId), ChannelPermissions.class);
    }

    /**
     * 官方：PUT /channels/{channel_id}/members/{user_id}/permissions（修改子频道用户权限），成功 204 无响应体。
     *
     * @param request add/remove 十进制位图字符串，同位都为 1 表现为删除
     */
    public void updateUserPermissions(String channelId, String userId, ChannelPermissionUpdateRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        http.put(userPermissionsPath(channelId, userId), request);
    }

    /** 官方：PUT /channels/{channel_id}/members/{user_id}/permissions（修改子频道用户权限）异步版。 */
    public CompletableFuture<Void> updateUserPermissionsAsync(String channelId, String userId,
                                                              ChannelPermissionUpdateRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.putAsync(userPermissionsPath(channelId, userId), request);
    }

    /** 官方：GET /channels/{channel_id}/roles/{role_id}/permissions（获取子频道身份组权限）。 */
    public ChannelPermissions getRolePermissions(String channelId, String roleId) {
        return http.get(rolePermissionsPath(channelId, roleId), ChannelPermissions.class);
    }

    /** 官方：GET /channels/{channel_id}/roles/{role_id}/permissions（获取子频道身份组权限）异步版。 */
    public CompletableFuture<ChannelPermissions> getRolePermissionsAsync(String channelId, String roleId) {
        return http.getAsync(rolePermissionsPath(channelId, roleId), ChannelPermissions.class);
    }

    /**
     * 官方：PUT /channels/{channel_id}/roles/{role_id}/permissions（修改子频道身份组权限），成功 204 无响应体。
     * add/remove 位图语义与用户权限修改一致。
     */
    public void updateRolePermissions(String channelId, String roleId, ChannelPermissionUpdateRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        http.put(rolePermissionsPath(channelId, roleId), request);
    }

    /** 官方：PUT /channels/{channel_id}/roles/{role_id}/permissions（修改子频道身份组权限）异步版。 */
    public CompletableFuture<Void> updateRolePermissionsAsync(String channelId, String roleId,
                                                              ChannelPermissionUpdateRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.putAsync(rolePermissionsPath(channelId, roleId), request);
    }

    private static String userPermissionsPath(String channelId, String userId) {
        return "/channels/" + requireNotBlank(channelId, "channelId")
                + "/members/" + requireNotBlank(userId, "userId") + "/permissions";
    }

    private static String rolePermissionsPath(String channelId, String roleId) {
        return "/channels/" + requireNotBlank(channelId, "channelId")
                + "/roles/" + requireNotBlank(roleId, "roleId") + "/permissions";
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
