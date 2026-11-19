package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 子频道权限（ChannelPermissions）对象，「获取子频道用户权限 / 获取子频道身份组权限」共用同一结构。
 * userId 与 roleId 只会返回其中之一。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/channel_permissions/model.html">ChannelPermissions 模型</a>
 */
public class ChannelPermissions {

    /** 子频道 id */
    @JsonProperty("channel_id")
    private String channelId;

    /** 用户 id（用户权限接口返回） */
    @JsonProperty("user_id")
    private String userId;

    /** 身份组 id（身份组权限接口返回） */
    @JsonProperty("role_id")
    private String roleId;

    /** 用户/身份组拥有的子频道权限，十进制数值字符串形式的位图（如 "28671" 对应 0x6FFF） */
    @JsonProperty("permissions")
    private String permissions;

    public String getChannelId() {
        return channelId;
    }

    public String getUserId() {
        return userId;
    }

    public String getRoleId() {
        return roleId;
    }

    public String getPermissions() {
        return permissions;
    }
}
