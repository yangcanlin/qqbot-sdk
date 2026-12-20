package cn.meilinkj.qqbot.core.event.group;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.event.BotEvent;

/**
 * GROUP_BOT_RECV_SCOPE_CHANGE：机器人的消息接收范围发生变化时触发。
 * 官方归属 {@code GROUP_AND_C2C_EVENT (1<<25)}，自 2026-12-18 起承接已下线的
 * GROUP_MSG_RECEIVE / GROUP_MSG_REJECT 两个事件，并作为发送群聊消息接口 {@code event_id} 的合法来源之一。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/group_bot_recv_scope_change.html">机器人接收消息范围变更</a>
 */
public class GroupBotRecvScopeChangeEvent extends BotEvent {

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

    /** 变更后：all / only_mention / mention_and_context */
    @JsonProperty("recv_msg_setting")
    private String recvMsgSetting;

    /** 变更前 */
    @JsonProperty("previous_recv_msg_setting")
    private String previousRecvMsgSetting;

    public Long getTimestamp() {
        return timestamp;
    }

    public GroupBotRecvScopeChangeEvent setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
        return this;
    }

    public String getGroupOpenid() {
        return groupOpenid;
    }

    public GroupBotRecvScopeChangeEvent setGroupOpenid(String groupOpenid) {
        this.groupOpenid = groupOpenid;
        return this;
    }

    public String getBotOpenid() {
        return botOpenid;
    }

    public GroupBotRecvScopeChangeEvent setBotOpenid(String botOpenid) {
        this.botOpenid = botOpenid;
        return this;
    }

    public String getOpMemberOpenid() {
        return opMemberOpenid;
    }

    public GroupBotRecvScopeChangeEvent setOpMemberOpenid(String opMemberOpenid) {
        this.opMemberOpenid = opMemberOpenid;
        return this;
    }

    public String getRecvMsgSetting() {
        return recvMsgSetting;
    }

    public GroupBotRecvScopeChangeEvent setRecvMsgSetting(String recvMsgSetting) {
        this.recvMsgSetting = recvMsgSetting;
        return this;
    }

    public String getPreviousRecvMsgSetting() {
        return previousRecvMsgSetting;
    }

    public GroupBotRecvScopeChangeEvent setPreviousRecvMsgSetting(String previousRecvMsgSetting) {
        this.previousRecvMsgSetting = previousRecvMsgSetting;
        return this;
    }
}
