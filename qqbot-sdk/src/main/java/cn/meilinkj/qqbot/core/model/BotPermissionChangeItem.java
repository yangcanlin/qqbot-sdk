package cn.meilinkj.qqbot.core.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GROUP_BOT_PERMISSION_CHANGE 事件中的一条权限变更（官方 schema {@code BotPermissionChangeItem}）。
 * 一次操作修改的多项权限在同一事件内下发。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/group_bot_permission_change.html">机器人管理员权限变更</a>
 */
public class BotPermissionChangeItem {

    /** 权限项，与 {@link BotPermissionItem#getPermission()} 同一套取值 */
    @JsonProperty("permission")
    private String permission;

    /** 变更后是否开启 */
    @JsonProperty("enabled")
    private Boolean enabled;

    public String getPermission() {
        return permission;
    }

    public BotPermissionChangeItem setPermission(String permission) {
        this.permission = permission;
        return this;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public BotPermissionChangeItem setEnabled(Boolean enabled) {
        this.enabled = enabled;
        return this;
    }
}
