package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 创建频道身份组（POST /guilds/{guild_id}/roles）响应体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/post_guild_role.html">创建频道身份组</a>
 */
public class RoleCreateResult {

    /** 新建身份组 ID */
    @JsonProperty("role_id")
    private String roleId;

    /** 所创建的频道身份组对象 */
    @JsonProperty("role")
    private Role role;

    public String getRoleId() {
        return roleId;
    }

    public Role getRole() {
        return role;
    }
}
