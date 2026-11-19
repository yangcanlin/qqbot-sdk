package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 频道身份组（Role）对象。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/member/role_model.html">Role 模型</a>
 */
public class Role {

    /** 系统默认身份组：全体成员 */
    public static final String DEFAULT_ROLE_EVERYONE = "1";
    /** 系统默认身份组：管理员 */
    public static final String DEFAULT_ROLE_ADMIN = "2";
    /** 系统默认身份组：群主/创建者 */
    public static final String DEFAULT_ROLE_OWNER = "4";
    /** 系统默认身份组：子频道管理员（加/退组成员时需携带 channel 指定子频道） */
    public static final String DEFAULT_ROLE_CHANNEL_ADMIN = "5";

    /** 身份组 ID */
    @JsonProperty("id")
    private String id;

    /** 名称 */
    @JsonProperty("name")
    private String name;

    /** ARGB 的 HEX 十六进制颜色值转换后的十进制数值（uint32，可超过 int 范围，故用 Long） */
    @JsonProperty("color")
    private Long color;

    /** 是否在成员列表中单独展示: 0-否, 1-是 */
    @JsonProperty("hoist")
    private Integer hoist;

    /** 人数 */
    @JsonProperty("number")
    private Integer number;

    /** 成员上限 */
    @JsonProperty("member_limit")
    private Integer memberLimit;

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Long getColor() {
        return color;
    }

    public Integer getHoist() {
        return hoist;
    }

    public Integer getNumber() {
        return number;
    }

    public Integer getMemberLimit() {
        return memberLimit;
    }
}
