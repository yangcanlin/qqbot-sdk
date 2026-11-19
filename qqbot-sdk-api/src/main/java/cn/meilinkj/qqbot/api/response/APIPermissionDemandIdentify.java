package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 权限接口唯一标识（官方模型页 APIPermissionDemandIdentify），
 * 作为 {@link APIPermissionDemand} 的 api_identify 字段与授权链接请求体的 api_identify 字段。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/api_permissions/model.html">接口权限对象</a>
 */
public class APIPermissionDemandIdentify {

    /** API 接口名，例如 /guilds/{guild_id}/members/{user_id} */
    @JsonProperty("path")
    private String path;

    /** 请求方法，例如 GET */
    @JsonProperty("method")
    private String method;

    public static APIPermissionDemandIdentify of(String path, String method) {
        APIPermissionDemandIdentify identify = new APIPermissionDemandIdentify();
        identify.path = path;
        identify.method = method;
        return identify;
    }

    public String getPath() {
        return path;
    }

    public APIPermissionDemandIdentify setPath(String path) {
        this.path = path;
        return this;
    }

    public String getMethod() {
        return method;
    }

    public APIPermissionDemandIdentify setMethod(String method) {
        this.method = method;
        return this;
    }
}
