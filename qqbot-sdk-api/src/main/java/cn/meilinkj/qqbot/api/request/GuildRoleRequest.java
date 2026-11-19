package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 创建/修改频道身份组请求体（POST /guilds/{guild_id}/roles、PATCH /guilds/{guild_id}/roles/{role_id}）。
 * 字段均非必填但至少传一个，默认为空或 0；PATCH 只修改传入的字段。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/post_guild_role.html">创建频道身份组</a>
 */
public class GuildRoleRequest {

    /** 身份组名称 */
    @JsonProperty("name")
    private String name;

    /** ARGB 的 HEX 十六进制颜色值转换后的十进制数值（uint32，可超过 int 范围，故用 Long） */
    @JsonProperty("color")
    private Long color;

    /** 在成员列表中单独展示: 0-否, 1-是（官方字段表为 int32；官方示例中传的是字符串 "1"，以字段表为准） */
    @JsonProperty("hoist")
    private Integer hoist;

    public static GuildRoleRequest of(String name, Long color, Integer hoist) {
        return new GuildRoleRequest().setName(name).setColor(color).setHoist(hoist);
    }

    public String getName() {
        return name;
    }

    public GuildRoleRequest setName(String name) {
        this.name = name;
        return this;
    }

    public Long getColor() {
        return color;
    }

    public GuildRoleRequest setColor(Long color) {
        this.color = color;
        return this;
    }

    public Integer getHoist() {
        return hoist;
    }

    public GuildRoleRequest setHoist(Integer hoist) {
        this.hoist = hoist;
        return this;
    }
}
