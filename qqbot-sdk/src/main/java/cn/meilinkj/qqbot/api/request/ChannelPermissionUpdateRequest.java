package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 修改子频道用户/身份组权限请求体（PUT /channels/{channel_id}/members|roles/{id}/permissions，成功 204）。
 * add/remove 均为字符串形式的十进制位图；同位都为 1 时表现为删除权限；不支持修改「可管理子频道」权限(1&lt;&lt;1)。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/channel_permissions/put_channel_permissions.html">修改子频道用户权限</a>
 */
public class ChannelPermissionUpdateRequest {

    /** 授予权限：add 对应位置 1 */
    @JsonProperty("add")
    private String add;

    /** 删除权限：remove 对应位置 1 */
    @JsonProperty("remove")
    private String remove;

    public static ChannelPermissionUpdateRequest of(String add, String remove) {
        return new ChannelPermissionUpdateRequest().setAdd(add).setRemove(remove);
    }

    public String getAdd() {
        return add;
    }

    public ChannelPermissionUpdateRequest setAdd(String add) {
        this.add = add;
        return this;
    }

    public String getRemove() {
        return remove;
    }

    public ChannelPermissionUpdateRequest setRemove(String remove) {
        this.remove = remove;
        return this;
    }
}
