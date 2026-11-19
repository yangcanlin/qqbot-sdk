package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 接口权限对象（官方模型页 APIPermission），「获取机器人在频道可用权限列表」响应数组元素。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/api_permissions/model.html">接口权限对象</a>
 */
public class APIPermission {

    /** 已授权（官方：auth_status 为 1 时已授权） */
    public static final int AUTH_STATUS_AUTHORIZED = 1;

    /** 未授权 */
    public static final int AUTH_STATUS_UNAUTHORIZED = 0;

    /** API 接口名，例如 /guilds/{guild_id}/members/{user_id} */
    @JsonProperty("path")
    private String path;

    /** 请求方法，例如 GET */
    @JsonProperty("method")
    private String method;

    /** API 接口名称，例如 获取频道信息 */
    @JsonProperty("desc")
    private String desc;

    /** 授权状态，为 1 时已授权 */
    @JsonProperty("auth_status")
    private Integer authStatus;

    public String getPath() {
        return path;
    }

    public String getMethod() {
        return method;
    }

    public String getDesc() {
        return desc;
    }

    public Integer getAuthStatus() {
        return authStatus;
    }

    /** 便捷判断：该接口权限是否已授权（auth_status == 1）。 */
    public boolean isAuthorized() {
        return authStatus != null && authStatus == AUTH_STATUS_AUTHORIZED;
    }
}
