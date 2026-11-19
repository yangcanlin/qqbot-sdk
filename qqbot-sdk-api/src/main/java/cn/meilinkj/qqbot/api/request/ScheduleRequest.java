package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 创建/修改日程请求中的 schedule 对象（官方说明：日程对象，不需要带 {@code id}）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/post_schedule.html">创建日程</a>
 * 与 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/patch_schedule.html">修改日程</a>
 *
 * <p>时间戳字段官方类型为字符串毫秒；{@code remindType} 为官方 RemindType 枚举字符串：
 * "0" 不提醒、"1" 开始时提醒、"2" 开始前 5 分钟、"3" 前 15 分钟、"4" 前 30 分钟、"5" 前 60 分钟。</p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ScheduleRequest {

    /** 提醒类型：不提醒 */
    public static final String REMIND_NONE = "0";
    /** 提醒类型：开始时提醒 */
    public static final String REMIND_ON_START = "1";
    /** 提醒类型：开始前 5 分钟提醒 */
    public static final String REMIND_5_MIN = "2";
    /** 提醒类型：开始前 15 分钟提醒 */
    public static final String REMIND_15_MIN = "3";
    /** 提醒类型：开始前 30 分钟提醒 */
    public static final String REMIND_30_MIN = "4";
    /** 提醒类型：开始前 60 分钟提醒 */
    public static final String REMIND_60_MIN = "5";

    /** 日程名称 */
    @JsonProperty("name")
    private String name;

    /** 日程描述（官方创建示例中未出现该字段，可选） */
    @JsonProperty("description")
    private String description;

    /** 日程开始时间戳(ms)，官方类型为字符串 */
    @JsonProperty("start_timestamp")
    private String startTimestamp;

    /** 日程结束时间戳(ms)，官方类型为字符串 */
    @JsonProperty("end_timestamp")
    private String endTimestamp;

    /** 日程开始时跳转到的子频道 id，官方示例为 "0" */
    @JsonProperty("jump_channel_id")
    private String jumpChannelId;

    /** 日程提醒类型，取值见 REMIND_* 常量 */
    @JsonProperty("remind_type")
    private String remindType;

    /**
     * 快捷构造：名称 + 起止毫秒时间戳（long 自动转官方要求的字符串）。
     * remindType 需另行通过 {@link #setRemindType(String)} 指定。
     */
    public static ScheduleRequest of(String name, long startTimestampMs, long endTimestampMs) {
        return new ScheduleRequest()
                .setName(name)
                .setStartTimestamp(String.valueOf(startTimestampMs))
                .setEndTimestamp(String.valueOf(endTimestampMs));
    }

    public String getName() {
        return name;
    }

    public ScheduleRequest setName(String name) {
        this.name = name;
        return this;
    }

    public String getDescription() {
        return description;
    }

    public ScheduleRequest setDescription(String description) {
        this.description = description;
        return this;
    }

    public String getStartTimestamp() {
        return startTimestamp;
    }

    public ScheduleRequest setStartTimestamp(String startTimestamp) {
        this.startTimestamp = startTimestamp;
        return this;
    }

    public ScheduleRequest setStartTimestamp(long startTimestampMs) {
        this.startTimestamp = String.valueOf(startTimestampMs);
        return this;
    }

    public String getEndTimestamp() {
        return endTimestamp;
    }

    public ScheduleRequest setEndTimestamp(String endTimestamp) {
        this.endTimestamp = endTimestamp;
        return this;
    }

    public ScheduleRequest setEndTimestamp(long endTimestampMs) {
        this.endTimestamp = String.valueOf(endTimestampMs);
        return this;
    }

    public String getJumpChannelId() {
        return jumpChannelId;
    }

    public ScheduleRequest setJumpChannelId(String jumpChannelId) {
        this.jumpChannelId = jumpChannelId;
        return this;
    }

    public String getRemindType() {
        return remindType;
    }

    public ScheduleRequest setRemindType(String remindType) {
        this.remindType = remindType;
        return this;
    }
}
