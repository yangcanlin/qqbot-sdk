package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 删除频道成员请求体（DELETE /guilds/{guild_id}/members/{user_id}，成功 204 无响应体）。
 * 两个字段均非必填；操作成功会触发「频道成员删除事件」。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/member/delete_member.html">删除频道成员</a>
 */
public class GuildMemberDeleteRequest {

    /** 不撤回消息（官方默认值） */
    public static final int KEEP_HISTORY_MSG = 0;

    /** 撤回全部消息（delete_history_msg_days 仅支持固定天数 3/7/15/30 与 -1） */
    public static final int DELETE_ALL_MSG = -1;

    /** 删除成员的同时，将该用户添加到频道黑名单中 */
    @JsonProperty("add_blacklist")
    private Boolean addBlacklist;

    /** 删除成员的同时撤回该成员的消息，指定撤回时间范围；仅支持 3/7/15/30 固定天数，-1 撤回全部，默认 0 不撤回 */
    @JsonProperty("delete_history_msg_days")
    private Integer deleteHistoryMsgDays;

    public static GuildMemberDeleteRequest of(Boolean addBlacklist, Integer deleteHistoryMsgDays) {
        return new GuildMemberDeleteRequest().setAddBlacklist(addBlacklist).setDeleteHistoryMsgDays(deleteHistoryMsgDays);
    }

    public Boolean getAddBlacklist() {
        return addBlacklist;
    }

    public GuildMemberDeleteRequest setAddBlacklist(Boolean addBlacklist) {
        this.addBlacklist = addBlacklist;
        return this;
    }

    public Integer getDeleteHistoryMsgDays() {
        return deleteHistoryMsgDays;
    }

    public GuildMemberDeleteRequest setDeleteHistoryMsgDays(Integer deleteHistoryMsgDays) {
        if (deleteHistoryMsgDays != null && deleteHistoryMsgDays != DELETE_ALL_MSG
                && deleteHistoryMsgDays != KEEP_HISTORY_MSG
                && deleteHistoryMsgDays != 3 && deleteHistoryMsgDays != 7
                && deleteHistoryMsgDays != 15 && deleteHistoryMsgDays != 30) {
            throw new IllegalArgumentException("delete_history_msg_days 仅支持 0(默认不撤回)/3/7/15/30 或 -1（撤回全部）");
        }
        this.deleteHistoryMsgDays = deleteHistoryMsgDays;
        return this;
    }
}
