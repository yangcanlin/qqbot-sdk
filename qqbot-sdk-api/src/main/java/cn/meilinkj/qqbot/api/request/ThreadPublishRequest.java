package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 发表帖子 PUT /channels/{channel_id}/threads 的请求体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/put_thread.html">发表帖子</a>
 *
 * <p>官方 api-v2 参数表<b>仅有 title/content/format 三个字段</b>（旧版 v1 的 choose_category_for_post 不属于本页）；
 * 三个字段官方表格均未标注必填。{@code format} 取值参考官方 Format 枚举：
 * 1 普通文本、2 HTML、3 Markdown、4 JSON（content 可参照 RichText 结构）。</p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ThreadPublishRequest {

    /** 文本格式：普通文本 */
    public static final int FORMAT_TEXT = 1;
    /** 文本格式：HTML */
    public static final int FORMAT_HTML = 2;
    /** 文本格式：Markdown */
    public static final int FORMAT_MARKDOWN = 3;
    /** 文本格式：JSON（content 可参照 RichText 结构） */
    public static final int FORMAT_JSON = 4;

    /** 帖子标题 */
    @JsonProperty("title")
    private String title;

    /** 帖子内容 */
    @JsonProperty("content")
    private String content;

    /** 帖子文本格式，取值见 FORMAT_* 常量 */
    @JsonProperty("format")
    private Integer format;

    public static ThreadPublishRequest of(String title, String content, int format) {
        return new ThreadPublishRequest().setTitle(title).setContent(content).setFormat(format);
    }

    public String getTitle() {
        return title;
    }

    public ThreadPublishRequest setTitle(String title) {
        this.title = title;
        return this;
    }

    public String getContent() {
        return content;
    }

    public ThreadPublishRequest setContent(String content) {
        this.content = content;
        return this;
    }

    public Integer getFormat() {
        return format;
    }

    public ThreadPublishRequest setFormat(Integer format) {
        this.format = format;
        return this;
    }
}
