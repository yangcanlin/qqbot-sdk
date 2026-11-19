package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 「获取帖子列表」GET /channels/{channel_id}/threads 的响应体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/get_threads_list.html">获取帖子列表</a>
 *
 * <p>官方本页<b>无 cookie/游标等分页参数</b>，仅以 {@code is_finish}（0 否 / 1 是）标识是否拉取完毕，
 * 且未说明续拉方式；故本 SDK 不提供分页请求参数，原样透出该标识。</p>
 */
public class ThreadListResponse {

    /** 帖子列表（返回值里的 content 字段可参照 RichText 结构，见 {@link ThreadInfo#getContent()}） */
    @JsonProperty("threads")
    private List<Thread> threads;

    /** 是否拉取完毕（0：否；1：是），uint32 */
    @JsonProperty("is_finish")
    private Integer isFinish;

    public List<Thread> getThreads() {
        return threads;
    }

    public Integer getIsFinish() {
        return isFinish;
    }
}
