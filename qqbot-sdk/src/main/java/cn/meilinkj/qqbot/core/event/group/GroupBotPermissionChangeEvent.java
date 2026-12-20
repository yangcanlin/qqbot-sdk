package cn.meilinkj.qqbot.core.event.group;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.model.BotPermissionChangeItem;

import java.util.List;

/**
 * GROUP_BOT_PERMISSION_CHANGE：群管理修改机器人的管理员权限项时触发，一次操作修改的多项权限在同一事件内下发。
 * 官方归属 {@code GROUP_AND_C2C_EVENT (1<<25)}。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/group_bot_permission_change.html">机器人管理员权限变更</a>
 */
public class GroupBotPermissionChangeEvent extends BotEvent {

    /** 事件时间戳（Unix 秒） */
    @JsonProperty("timestamp")
    private Long timestamp;

    @JsonProperty("group_openid")
    private String groupOpenid;

    @JsonProperty("bot_openid")
    private String botOpenid;

    /** 操作者 OpenID */
    @JsonProperty("op_member_openid")
    private String opMemberOpenid;

    /** 本次变更的权限项 */
    @JsonProperty("changes")
    private List<BotPermissionChangeItem> changes;

    public Long getTimestamp() {
        return timestamp;
    }

    public GroupBotPermissionChangeEvent setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
        return this;
    }

    public String getGroupOpenid() {
        return groupOpenid;
    }

    public GroupBotPermissionChangeEvent setGroupOpenid(String groupOpenid) {
        this.groupOpenid = groupOpenid;
        return this;
    }

    public String getBotOpenid() {
        return botOpenid;
    }

    public GroupBotPermissionChangeEvent setBotOpenid(String botOpenid) {
        this.botOpenid = botOpenid;
        return this;
    }

    public String getOpMemberOpenid() {
        return opMemberOpenid;
    }

    public GroupBotPermissionChangeEvent setOpMemberOpenid(String opMemberOpenid) {
        this.opMemberOpenid = opMemberOpenid;
        return this;
    }

    public List<BotPermissionChangeItem> getChanges() {
        return changes;
    }

    public GroupBotPermissionChangeEvent setChanges(List<BotPermissionChangeItem> changes) {
        this.changes = changes;
        return this;
    }
}
