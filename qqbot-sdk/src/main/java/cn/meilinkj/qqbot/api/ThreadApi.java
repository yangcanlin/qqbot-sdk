package cn.meilinkj.qqbot.api;

import com.fasterxml.jackson.databind.JsonNode;
import cn.meilinkj.qqbot.api.request.ThreadPublishRequest;
import cn.meilinkj.qqbot.api.response.Thread;
import cn.meilinkj.qqbot.api.response.ThreadListResponse;
import cn.meilinkj.qqbot.api.response.ThreadPublishResponse;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import cn.meilinkj.qqbot.core.util.JsonUtil;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 论坛帖子接口，对齐官方「服务端接口/内容管理/论坛（帖子）」全部 4 个端点。
 * （类名沿用官方 Thread 模型，见 {@link Thread}。）
 *
 * <p>权限（官方原文，四个接口页同段「注意」）：公域机器人暂不支持申请，仅<b>私域机器人</b>可用，选择私域机器人后默认开通；
 * 开通后需要先将机器人从频道移除，然后重新添加，方可生效。频控官方未标注。</p>
 *
 * <ul>
 *   <li>获取帖子列表：GET /channels/{channel_id}/threads（响应 is_finish 标识是否拉取完毕，官方无续拉参数）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/get_threads_list.html">文档</a></li>
 *   <li>获取帖子详情：GET /channels/{channel_id}/threads/{thread_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/get_thread.html">文档</a></li>
 *   <li>发表帖子：PUT /channels/{channel_id}/threads（异步任务，返回 task_id）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/put_thread.html">文档</a></li>
 *   <li>删除帖子：DELETE /channels/{channel_id}/threads/{thread_id}（成功 204 无响应体）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/forum/delete_thread.html">文档</a></li>
 * </ul>
 */
public class ThreadApi {

    private final HttpApiClient http;

    public ThreadApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：GET /channels/{channel_id}/threads（获取帖子列表）。
     * 分页语义（官方原文）：响应仅带 {@code is_finish}（0 否 / 1 是）标识是否拉取完毕，
     * <b>官方本页无 cookie、无游标等续拉参数</b>（未说明如何续拉），故本方法一次请求返回原始响应；
     * 列表项 content 字段为 RichText 结构的 JSON 字符串，见 {@link Thread} 与 {@code ThreadInfo}。
     */
    public ThreadListResponse getThreads(String channelId) {
        return http.get(threadsPath(channelId), ThreadListResponse.class);
    }

    /** 官方：GET /channels/{channel_id}/threads（获取帖子列表）异步版。 */
    public CompletableFuture<ThreadListResponse> getThreadsAsync(String channelId) {
        return http.getAsync(threadsPath(channelId), ThreadListResponse.class);
    }

    /** 官方：GET /channels/{channel_id}/threads/{thread_id}（获取帖子详情），响应外层包装 thread 字段（ThreadInfo 类型标注，官方示例实际带 Thread 外层结构）。 */
    public Thread getThread(String channelId, String threadId) {
        JsonNode node = http.executeRaw("GET", threadPath(channelId, threadId), null);
        return toThread(node);
    }

    /** 官方：GET /channels/{channel_id}/threads/{thread_id}（获取帖子详情）异步版。 */
    public CompletableFuture<Thread> getThreadAsync(String channelId, String threadId) {
        return CompletableFuture.supplyAsync(() -> getThread(channelId, threadId));
    }

    /**
     * 官方：PUT /channels/{channel_id}/threads（发表帖子），请求体仅 title/content/format（format 1 文本 / 2 HTML / 3 Markdown / 4 JSON）；
     * 创建成功后返回异步任务 ID（task_id）与秒级 create_time，最终结果经 FORUM_PUBLISH_AUDIT_RESULT 审核事件确认。
     */
    public ThreadPublishResponse publishThread(String channelId, ThreadPublishRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.put(threadsPath(channelId), request, ThreadPublishResponse.class);
    }

    /** 官方：PUT /channels/{channel_id}/threads（发表帖子）异步版。 */
    public CompletableFuture<ThreadPublishResponse> publishThreadAsync(String channelId, ThreadPublishRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.putAsync(threadsPath(channelId), request, ThreadPublishResponse.class);
    }

    /** 官方：DELETE /channels/{channel_id}/threads/{thread_id}（删除帖子），无响应体，成功返回 HTTP 204。 */
    public void deleteThread(String channelId, String threadId) {
        http.delete(threadPath(channelId, threadId));
    }

    /** 官方：DELETE /channels/{channel_id}/threads/{thread_id}（删除帖子）异步版。 */
    public CompletableFuture<Void> deleteThreadAsync(String channelId, String threadId) {
        return http.deleteAsync(threadPath(channelId, threadId));
    }

    private static String threadsPath(String channelId) {
        return "/channels/" + requireNotBlank(channelId, "channelId") + "/threads";
    }

    private static String threadPath(String channelId, String threadId) {
        return threadsPath(channelId) + "/" + requireNotBlank(threadId, "threadId");
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    /** 官方详情响应外层为 thread 字段；兼容直接返回 Thread 本体的形态。 */
    private static Thread toThread(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        JsonNode thread = node.has("thread") ? node.get("thread") : node;
        return JsonUtil.mapper().convertValue(thread, Thread.class);
    }
}
