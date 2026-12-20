package cn.meilinkj.qqbot.core.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 机器人管理员权限项及群主授权状态（官方 schema {@code BotPermissionItem}）。
 * 同时出现在 GET /v2/groups/{group_openid}/bot_state 响应与 GROUP_MEMBER_ROLE_CHANGE 事件体中。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_bot_state.get.html">获取机器人群内状态</a>
 */
public class BotPermissionItem {

    /** 权限项：remove_member / recall_others_message / at_all_members */
    @JsonProperty("permission")
    private String permission;

    /** 群主是否授权机器人使用该项 */
    @JsonProperty("group_authorized")
    private Boolean groupAuthorized;

    public String getPermission() {
        return permission;
    }

    public BotPermissionItem setPermission(String permission) {
        this.permission = permission;
        return this;
    }

    public Boolean getGroupAuthorized() {
        return groupAuthorized;
    }

    public BotPermissionItem setGroupAuthorized(Boolean groupAuthorized) {
        this.groupAuthorized = groupAuthorized;
        return this;
    }
}
