package cn.meilinkj.qqbot.core.event.group;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.event.BotEvent;

/**
 * GROUP_BOT_PROACTIVE_MSG_CHANGE：群主或管理员开启或关闭机器人主动消息能力时触发。
 * 官方归属 {@code GROUP_AND_C2C_EVENT (1<<25)}。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/group_bot_proactive_msg_change.html">机器人主动消息开关变更</a>
 */
public class GroupBotProactiveMsgChangeEvent extends BotEvent {

    /** 事件时间戳（Unix 秒） */
    @JsonProperty("timestamp")
    private Long timestamp;

    @JsonProperty("group_openid")
    private String groupOpenid;

    @JsonProperty("bot_openid")
    private String botOpenid;

    /** 操作者 openid */
    @JsonProperty("op_member_openid")
    private String opMemberOpenid;

    /** 变更后是否允许主动消息 */
    @JsonProperty("allow_proactive_msg")
    private Boolean allowProactiveMsg;

    /** 变更前是否允许主动消息 */
    @JsonProperty("previous_allow_proactive_msg")
    private Boolean previousAllowProactiveMsg;

    public Long getTimestamp() {
        return timestamp;
    }

    public GroupBotProactiveMsgChangeEvent setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
        return this;
    }

    public String getGroupOpenid() {
        return groupOpenid;
    }

    public GroupBotProactiveMsgChangeEvent setGroupOpenid(String groupOpenid) {
        this.groupOpenid = groupOpenid;
        return this;
    }

    public String getBotOpenid() {
        return botOpenid;
    }

    public GroupBotProactiveMsgChangeEvent setBotOpenid(String botOpenid) {
        this.botOpenid = botOpenid;
        return this;
    }

    public String getOpMemberOpenid() {
        return opMemberOpenid;
    }

    public GroupBotProactiveMsgChangeEvent setOpMemberOpenid(String opMemberOpenid) {
        this.opMemberOpenid = opMemberOpenid;
        return this;
    }

    public Boolean getAllowProactiveMsg() {
        return allowProactiveMsg;
    }

    public GroupBotProactiveMsgChangeEvent setAllowProactiveMsg(Boolean allowProactiveMsg) {
        this.allowProactiveMsg = allowProactiveMsg;
        return this;
    }

    public Boolean getPreviousAllowProactiveMsg() {
        return previousAllowProactiveMsg;
    }

    public GroupBotProactiveMsgChangeEvent setPreviousAllowProactiveMsg(Boolean previousAllowProactiveMsg) {
        this.previousAllowProactiveMsg = previousAllowProactiveMsg;
        return this;
    }
}
