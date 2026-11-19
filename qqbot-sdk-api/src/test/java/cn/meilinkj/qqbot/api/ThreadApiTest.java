package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.ThreadPublishRequest;
import cn.meilinkj.qqbot.api.response.Thread;
import cn.meilinkj.qqbot.api.response.ThreadListResponse;
import cn.meilinkj.qqbot.api.response.ThreadPublishResponse;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import cn.meilinkj.qqbot.core.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 论坛帖子接口路径、请求体与响应解析测试，对齐官方「内容管理/论坛」4 个端点。
 * 重点校验：列表无 cookie 参数、is_finish 解析；put_thread 仅 title/content/format，响应异步 task_id + 秒级 create_time；删除 204。
 */
class ThreadApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private ThreadApi api;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        QQBotConfig config = QQBotConfig.builder("app-id", "app-secret")
                .baseUrl(server.url("/").toString().replaceAll("/$", ""))
                .requestsPerSecond(1000)
                .build();
        OkHttpClient client = new OkHttpClient();
        http = new HttpApiClient(config, new AccessTokenManager(config, client), client);
        api = new ThreadApi(http);
        server.enqueue(new MockResponse().setBody("{\"access_token\":\"T1\",\"expires_in\":\"7200\"}"));
    }

    @AfterEach
    void tearDown() throws IOException {
        http.shutdown();
        server.shutdown();
    }

    private void enqueueOk(String body) {
        server.enqueue(new MockResponse().setBody(body));
    }

    @Test
    void listThreadsParsesIsFinishAndRichTextJsonStringContent() throws Exception {
        enqueueOk("{\"threads\":[{\"guild_id\":\"75827011639035987\",\"channel_id\":\"2324603\","
                + "\"author_id\":\"144115218680332809\",\"thread_info\":{\"thread_id\":\"B_591-1645416537\","
                + "\"title\":\"帖子标题1\",\"content\":\"{\\\"paragraphs\\\":[{\\\"elems\\\":[{\\\"text\\\":"
                + "{\\\"text\\\":\\\"发送消息\\\"},\\\"type\\\":1}],\\\"props\\\":{}}]}\","
                + "\"date_time\":\"2022-02-21T12:08:57+08:00\"}}],\"is_finish\":1}");
        ThreadListResponse page = api.getThreads("2324603");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        // 官方本页无 cookie/游标等分页 Query 参数
        assertEquals("/channels/2324603/threads", request.getPath());
        assertFalse(request.getPath().contains("?"));
        assertEquals(1, page.getIsFinish().intValue());
        assertEquals(1, page.getThreads().size());
        Thread thread = page.getThreads().get(0);
        assertEquals("75827011639035987", thread.getGuildId());
        assertEquals("144115218680332809", thread.getAuthorId());
        assertEquals("帖子标题1", thread.getThreadInfo().getTitle());
        assertEquals("2022-02-21T12:08:57+08:00", thread.getThreadInfo().getDateTime());
        // 列表项 content 是 RichText 序列化后的 JSON 字符串
        String content = thread.getThreadInfo().getContent();
        assertTrue(content.startsWith("{\"paragraphs\""));
        JsonNode richText = JsonUtil.tree(content);
        assertEquals("发送消息", richText.get("paragraphs").get(0).get("elems").get(0)
                .get("text").get("text").asText());

        enqueueOk("{\"threads\":[],\"is_finish\":0}");
        ThreadListResponse unfinished = api.getThreads("2324603");
        assertEquals(0, unfinished.getIsFinish().intValue());
        assertEquals(0, unfinished.getThreads().size());
    }

    @Test
    void threadDetailUnwrapsThreadField() throws Exception {
        enqueueOk("{\"thread\":{\"guild_id\":\"75827011639035987\",\"channel_id\":\"2324603\","
                + "\"author_id\":\"144115218680332809\",\"thread_info\":{\"thread_id\":\"B_790-1645413753\","
                + "\"title\":\"帖子标题\",\"content\":\"{\\\"paragraphs\\\":[]}\","
                + "\"date_time\":\"2022-02-21T11:22:33+08:00\"}}}");
        Thread detail = api.getThread("2324603", "B_790-1645413753");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/channels/2324603/threads/B_790-1645413753", request.getPath());
        assertEquals("2324603", detail.getChannelId());
        assertEquals("B_790-1645413753", detail.getThreadInfo().getThreadId());
        assertEquals("帖子标题", detail.getThreadInfo().getTitle());

        assertThrows(IllegalArgumentException.class, () -> api.getThread("C1", " "));
    }

    @Test
    void publishThreadBodyOnlyTitleContentFormatAndReturnsTaskId() throws Exception {
        enqueueOk("{\"task_id\":\"1645413752912602306\",\"create_time\":\"1645503180\"}");
        ThreadPublishResponse published = api.publishThread("C1",
                ThreadPublishRequest.of("title", "<html lang=\"en-US\"><body>demo</body></html>",
                        ThreadPublishRequest.FORMAT_HTML));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("PUT", request.getMethod());
        assertEquals("/channels/C1/threads", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        assertEquals("title", body.get("title").asText());
        assertEquals("<html lang=\"en-US\"><body>demo</body></html>", body.get("content").asText());
        assertEquals(2, body.get("format").asInt());
        // 官方 api-v2 参数表只有 title/content/format，无旧版 v1 的 choose_category_for_post
        assertFalse(body.has("choose_category_for_post"));
        // 发帖是异步任务：返回 task_id，create_time 为秒级时间戳字符串
        assertEquals("1645413752912602306", published.getTaskId());
        assertEquals("1645503180", published.getCreateTime());
    }

    @Test
    void deleteThreadReturns204NoBody() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204).setBody(""));
        api.deleteThread("2324603", "B_790-1645413753");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals("/channels/2324603/threads/B_790-1645413753", request.getPath());
    }
}
