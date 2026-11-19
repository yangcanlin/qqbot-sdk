package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.api.response.APIPermissionDemandIdentify;

/**
 * 发送频道接口权限授权链接请求体（官方「参数」表：channel_id / api_identify / desc，官方未标注必填列）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/api_permissions/post_api_permission_demand.html">发送授权链接</a>
 */
public class ApiPermissionDemandRequest {

    /** 授权链接发送的子频道 id */
    @JsonProperty("channel_id")
    private String channelId;

    /** api 权限需求标识对象（欲申请的接口 path + method） */
    @JsonProperty("api_identify")
    private APIPermissionDemandIdentify apiIdentify;

    /** 机器人申请对应的 API 接口权限后可以使用功能的描述 */
    @JsonProperty("desc")
    private String desc;

    /** 构造一条申请 {@code path}/{@code method} 接口权限的授权链接请求。 */
    public static ApiPermissionDemandRequest of(String channelId, String path, String method) {
        return new ApiPermissionDemandRequest()
                .setChannelId(channelId)
                .setApiIdentify(APIPermissionDemandIdentify.of(path, method));
    }

    public String getChannelId() {
        return channelId;
    }

    public ApiPermissionDemandRequest setChannelId(String channelId) {
        this.channelId = channelId;
        return this;
    }

    public APIPermissionDemandIdentify getApiIdentify() {
        return apiIdentify;
    }

    public ApiPermissionDemandRequest setApiIdentify(APIPermissionDemandIdentify apiIdentify) {
        this.apiIdentify = apiIdentify;
        return this;
    }

    public String getDesc() {
        return desc;
    }

    public ApiPermissionDemandRequest setDesc(String desc) {
        this.desc = desc;
        return this;
    }
}
