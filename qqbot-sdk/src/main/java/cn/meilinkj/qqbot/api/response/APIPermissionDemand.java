package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 接口权限需求授权链接对象（官方模型页 APIPermissionDemand），「发送机器人在频道接口权限的授权链接」响应体。
 * 注意：本接口返回的是授权链接信息，最终授权仍需频道管理员在客户端点击链接确认。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/api_permissions/post_api_permission_demand.html">发送授权链接</a>
 */
public class APIPermissionDemand {

    /** 申请接口权限的频道 id */
    @JsonProperty("guild_id")
    private String guildId;

    /** 接口权限需求授权链接发送的子频道 id */
    @JsonProperty("channel_id")
    private String channelId;

    /** 权限接口唯一标识 */
    @JsonProperty("api_identify")
    private APIPermissionDemandIdentify apiIdentify;

    /** 接口权限链接中的接口权限描述信息 */
    @JsonProperty("title")
    private String title;

    /** 接口权限链接中的机器人可使用功能的描述信息 */
    @JsonProperty("desc")
    private String desc;

    public String getGuildId() {
        return guildId;
    }

    public String getChannelId() {
        return channelId;
    }

    public APIPermissionDemandIdentify getApiIdentify() {
        return apiIdentify;
    }

    public String getTitle() {
        return title;
    }

    public String getDesc() {
        return desc;
    }
}
