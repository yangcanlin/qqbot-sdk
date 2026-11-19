package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 帖子主帖内容 ThreadInfo（官方论坛模型：thread_id/title/content/date_time）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/model.html">论坛模型</a>
 *
 * <p>注意：HTTP 接口（列表/详情）响应中的 {@code title}/{@code content} 均为<b>字符串</b>，
 * content 内部为 RichText 结构（paragraphs/elems）序列化后的 JSON 字符串，与 WS 事件里的
 * RichObject 数组形态不同；{@code date_time} 为 ISO8601 带时区格式。</p>
 */
public class ThreadInfo {

    /** 主帖 ID */
    @JsonProperty("thread_id")
    private String threadId;

    /** 帖子标题（HTTP 响应中为普通字符串） */
    @JsonProperty("title")
    private String title;

    /** 帖子内容（JSON 字符串，内部可参照 RichText 结构） */
    @JsonProperty("content")
    private String content;

    /** 发表时间，ISO8601 timestamp */
    @JsonProperty("date_time")
    private String dateTime;

    public String getThreadId() {
        return threadId;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public String getDateTime() {
        return dateTime;
    }
}
