package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 获取频道身份组列表（GET /guilds/{guild_id}/roles）响应体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/get_guild_roles.html">获取频道身份组列表</a>
 */
public class GuildRoles {

    /** 频道 ID */
    @JsonProperty("guild_id")
    private String guildId;

    /** 一组频道身份组对象 */
    @JsonProperty("roles")
    private List<Role> roles;

    /** 默认分组上限（官方响应示例为字符串） */
    @JsonProperty("role_num_limit")
    private String roleNumLimit;

    public String getGuildId() {
        return guildId;
    }

    public List<Role> getRoles() {
        return roles;
    }

    public String getRoleNumLimit() {
        return roleNumLimit;
    }
}
