package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 修改频道身份组（PATCH /guilds/{guild_id}/roles/{role_id}）响应体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/patch_guild_role.html">修改频道身份组</a>
 */
public class RoleUpdateResult {

    /** 频道 ID */
    @JsonProperty("guild_id")
    private String guildId;

    /** 身份组 ID */
    @JsonProperty("role_id")
    private String roleId;

    /** 修改后的频道身份组对象 */
    @JsonProperty("role")
    private Role role;

    public String getGuildId() {
        return guildId;
    }

    public String getRoleId() {
        return roleId;
    }

    public Role getRole() {
        return role;
    }
}
