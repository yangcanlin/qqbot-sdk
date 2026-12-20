package cn.meilinkj.qqbot.core.event.group;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.model.BotPermissionItem;

import java.util.List;

/**
 * GROUP_MEMBER_ROLE_CHANGE：机器人在群内的角色发生变化（被设为管理员或取消管理员）时触发；
 * 被设为管理员时携带当前管理员权限快照。官方归属 {@code GROUP_AND_C2C_EVENT (1<<25)}。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/group_member_role_change.html">群成员角色变更</a>
 *
 * <p>官方触发说明写「机器人在群内的角色发生变化」，字段却用 {@code member_openid}（被变更成员）而非
 * {@code bot_openid}，机器人自身被设为管理员时 {@code member_openid} 是否等于机器人 openid 官方未说明。</p>
 */
public class GroupMemberRoleChangeEvent extends BotEvent {

    /** 事件时间戳（Unix 秒） */
    @JsonProperty("timestamp")
    private Long timestamp;

    @JsonProperty("group_openid")
    private String groupOpenid;

    /** 被变更成员的 openid */
    @JsonProperty("member_openid")
    private String memberOpenid;

    /** 操作者 openid */
    @JsonProperty("op_member_openid")
    private String opMemberOpenid;

    /** 变更后角色：member / admin / owner */
    @JsonProperty("member_role")
    private String memberRole;

    /** 变更前角色 */
    @JsonProperty("previous_member_role")
    private String previousMemberRole;

    /** 当前管理员权限快照，查询失败时为空 */
    @JsonProperty("admin_permissions")
    private List<BotPermissionItem> adminPermissions;

    public Long getTimestamp() {
        return timestamp;
    }

    public GroupMemberRoleChangeEvent setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
        return this;
    }

    public String getGroupOpenid() {
        return groupOpenid;
    }

    public GroupMemberRoleChangeEvent setGroupOpenid(String groupOpenid) {
        this.groupOpenid = groupOpenid;
        return this;
    }

    public String getMemberOpenid() {
        return memberOpenid;
    }

    public GroupMemberRoleChangeEvent setMemberOpenid(String memberOpenid) {
        this.memberOpenid = memberOpenid;
        return this;
    }

    public String getOpMemberOpenid() {
        return opMemberOpenid;
    }

    public GroupMemberRoleChangeEvent setOpMemberOpenid(String opMemberOpenid) {
        this.opMemberOpenid = opMemberOpenid;
        return this;
    }

    public String getMemberRole() {
        return memberRole;
    }

    public GroupMemberRoleChangeEvent setMemberRole(String memberRole) {
        this.memberRole = memberRole;
        return this;
    }

    public String getPreviousMemberRole() {
        return previousMemberRole;
    }

    public GroupMemberRoleChangeEvent setPreviousMemberRole(String previousMemberRole) {
        this.previousMemberRole = previousMemberRole;
        return this;
    }

    public List<BotPermissionItem> getAdminPermissions() {
        return adminPermissions;
    }

    public GroupMemberRoleChangeEvent setAdminPermissions(List<BotPermissionItem> adminPermissions) {
        this.adminPermissions = adminPermissions;
        return this;
    }
}
