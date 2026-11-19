package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 「发表帖子」PUT /channels/{channel_id}/threads 的响应体（异步任务回执）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/put_thread.html">发表帖子</a>
 *
 * <p>发帖为异步任务：本响应仅返回任务 ID，最终发布结果需通过 FORUM_PUBLISH_AUDIT_RESULT 审核事件确认；
 * {@code createTime} 为<b>秒级</b>时间戳字符串（官方明确「单位：秒」，与日程毫秒时间戳不同）。</p>
 */
public class ThreadPublishResponse {

    /** 帖子任务 ID */
    @JsonProperty("task_id")
    private String taskId;

    /** 发帖时间戳，单位：秒（字符串类型） */
    @JsonProperty("create_time")
    private String createTime;

    public String getTaskId() {
        return taskId;
    }

    public String getCreateTime() {
        return createTime;
    }
}
