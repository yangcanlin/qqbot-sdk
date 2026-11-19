package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.model.channel.Member;

/**
 * 日程对象 Schedule，官方「内容管理/日程」模型。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/model.html">日程模型</a>
 *
 * <p>注意：官方将 {@code start_timestamp}/{@code end_timestamp} 定义为 <b>字符串类型的毫秒时间戳</b>，
 * {@code remind_type} 为字符串（RemindType 枚举："0" 不提醒、"1" 开始时、"2" 前 5 分钟、"3" 前 15 分钟、
 * "4" 前 30 分钟、"5" 前 60 分钟）。</p>
 */
public class Schedule {

    /** 日程 id */
    @JsonProperty("id")
    private String id;

    /** 日程名称 */
    @JsonProperty("name")
    private String name;

    /** 日程描述 */
    @JsonProperty("description")
    private String description;

    /** 日程开始时间戳(ms)，官方类型为字符串 */
    @JsonProperty("start_timestamp")
    private String startTimestamp;

    /** 日程结束时间戳(ms)，官方类型为字符串 */
    @JsonProperty("end_timestamp")
    private String endTimestamp;

    /** 创建者（Member 对象） */
    @JsonProperty("creator")
    private Member creator;

    /** 日程开始时跳转到的子频道 id */
    @JsonProperty("jump_channel_id")
    private String jumpChannelId;

    /** 日程提醒类型，取值参考官方 RemindType（"0"~"5"） */
    @JsonProperty("remind_type")
    private String remindType;

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getStartTimestamp() {
        return startTimestamp;
    }

    public String getEndTimestamp() {
        return endTimestamp;
    }

    public Member getCreator() {
        return creator;
    }

    public String getJumpChannelId() {
        return jumpChannelId;
    }

    public String getRemindType() {
        return remindType;
    }
}
