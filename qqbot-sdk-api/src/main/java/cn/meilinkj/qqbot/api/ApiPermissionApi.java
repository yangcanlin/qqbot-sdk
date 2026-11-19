package cn.meilinkj.qqbot.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import cn.meilinkj.qqbot.api.request.ApiPermissionDemandRequest;
import cn.meilinkj.qqbot.api.response.APIPermission;
import cn.meilinkj.qqbot.api.response.APIPermissionDemand;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import cn.meilinkj.qqbot.core.util.JsonUtil;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 接口授权管理接口，对齐官方「服务端接口/频道模块/接口授权管理」小节全部 2 个端点。
 *
 * <p>适用于频道（guild）体系的 API 接口权限申请流程：先查询机器人在频道内的可用权限列表，
 * 对未授权（auth_status != 1）的接口发送授权链接，由频道管理员在客户端点击确认后授权才会生效。</p>
 *
 * <ul>
 *   <li>获取机器人在频道可用权限列表：GET /guilds/{guild_id}/api_permission
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/api_permissions/get_guild_api_permission.html">文档</a></li>
 *   <li>发送机器人在频道接口权限的授权链接：POST /guilds/{guild_id}/api_permission/demand
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/api_permissions/post_api_permission_demand.html">文档</a></li>
 * </ul>
 */
public class ApiPermissionApi {

    private final HttpApiClient http;

    public ApiPermissionApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：GET /guilds/{guild_id}/api_permission（获取机器人在频道可用权限列表）。
     * 官方本页未给出频控与额外参数说明，返回 APIPermission 对象列表（响应体 apis 字段）。
     */
    public List<APIPermission> getApiPermissions(String guildId) {
        JsonNode node = http.executeRaw("GET", guildPath(guildId), null);
        return toPermissions(node);
    }

    /**
     * 官方：POST /guilds/{guild_id}/api_permission/demand（发送机器人在频道接口权限的授权链接）。
     *
     * <p>官方频控：每天只能在一个频道内发 3 条（默认值）频道权限授权链接。
     * 注意：接口成功仅表示授权链接已发出，最终授权需频道管理员在客户端点击链接确认。</p>
     */
    public APIPermissionDemand createApiPermissionDemand(String guildId, ApiPermissionDemandRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.post(guildPath(guildId) + "/demand", request, APIPermissionDemand.class);
    }

    /** 官方：POST /guilds/{guild_id}/api_permission/demand（发送授权链接）异步版，频控同同步版。 */
    public CompletableFuture<APIPermissionDemand> createApiPermissionDemandAsync(String guildId, ApiPermissionDemandRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.postAsync(guildPath(guildId) + "/demand", request, APIPermissionDemand.class);
    }

    private static String guildPath(String guildId) {
        return "/guilds/" + requireNotBlank(guildId, "guildId") + "/api_permission";
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    /** 官方响应示例为 apis 数组字段；与频道列表接口一致，同时兼容数组根形态。 */
    private static List<APIPermission> toPermissions(JsonNode node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        JsonNode items = node.isArray() ? node : node.path("apis");
        if (!items.isArray()) {
            return Collections.emptyList();
        }
        return JsonUtil.mapper().convertValue(items, new TypeReference<List<APIPermission>>() {
        });
    }
}
