package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.response.ReactionUsersResult;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 表情表态接口路径、204 状态码与 cookie 分页测试，对齐官方「服务端接口/消息收发/表情表态」3 个端点。
 */
class ReactionApiTest {

    private static final String BASE = "/channels/1013531/messages/08c095b7ba8ed4abd7e00110cbd83f3841489aa2bd9006/reactions/1/203";

    private MockWebServer server;
    private HttpApiClient http;
    private ReactionApi api;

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
        api = new ReactionApi(http);
        server.enqueue(new MockResponse().setBody("{\"access_token\":\"T1\",\"expires_in\":\"7200\"}"));
    }

    @AfterEach
    void tearDown() throws IOException {
        http.shutdown();
        server.shutdown();
    }

    private void enqueueNoContent() {
        server.enqueue(new MockResponse().setResponseCode(204));
    }

    @Test
    void addAndRemoveReactionUsePathParamsOnly() throws Exception {
        enqueueNoContent();
        api.addReaction("1013531",
                "08c095b7ba8ed4abd7e00110cbd83f3841489aa2bd9006", 1, "203");
        server.takeRequest();
        RecordedRequest put = server.takeRequest();
        assertEquals("PUT", put.getMethod());
        assertEquals(BASE, put.getPath());
        // 官方参数全在路径中，无请求体
        assertEquals(0, put.getBodySize());

        enqueueNoContent();
        api.removeReaction("1013531", "08c095b7ba8ed4abd7e00110cbd83f3841489aa2bd9006", 1, "203");
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals(BASE, delete.getPath());

        assertThrows(IllegalArgumentException.class, () -> api.addReaction("1013531", "M1", 1, " "));
        assertThrows(IllegalArgumentException.class, () -> api.removeReaction(" ", "M1", 1, "203"));
    }

    @Test
    void getReactionUsersFirstPageSendsLimitOnly() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"users\":[{\"id\":\"1158788878435714165\","
                + "\"username\":\"频道机器人\",\"avatar\":\"http://thirdqq.qlogo.cn/g?b=oidb&k=x&s=0\"}],"
                + "\"cookie\":\"1_2\",\"is_end\":false}"));
        ReactionUsersResult page = api.getReactionUsers("1013531",
                "08c095b7ba8ed4abd7e00110cbd83f3841489aa2bd9006", 1, "203", null, 20);
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals(BASE + "?limit=20", request.getPath());
        assertEquals(1, page.getUsers().size());
        assertEquals("1158788878435714165", page.getUsers().get(0).getId());
        assertEquals("频道机器人", page.getUsers().get(0).getUsername());
        assertEquals("1_2", page.getCookie());
        assertEquals(Boolean.FALSE, page.getIsEnd());
        assertFalse(page.isEnd());
        assertEquals(20, ReactionApi.DEFAULT_LIMIT);
        assertEquals(50, ReactionApi.MAX_LIMIT);

        assertThrows(IllegalArgumentException.class,
                () -> api.getReactionUsers("C1", "M1", 1, "203", null, 51));
        assertThrows(IllegalArgumentException.class,
                () -> api.getReactionUsers("C1", "M1", 1, "203", null, 0));
    }

    @Test
    void getReactionUsersNextPageSendsCookieAndEnds() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"users\":[],\"cookie\":\"\",\"is_end\":true}"));
        ReactionUsersResult last = api.getReactionUsers("1013531",
                "08c095b7ba8ed4abd7e00110cbd83f3841489aa2bd9006", 1, "203", "1_2", null);
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        // 官方：limit 只在第一次请求时设置，续拉只回传 cookie
        assertEquals(BASE + "?cookie=1_2", request.getPath());
        assertTrue(last.isEnd());
        assertEquals(0, last.getUsers().size());
    }

    @Test
    void asyncVariantsHitSamePaths() throws Exception {
        enqueueNoContent();
        api.addReactionAsync("1013531", "M1", 1, "203").join();
        server.takeRequest();
        RecordedRequest put = server.takeRequest();
        assertEquals("PUT", put.getMethod());
        assertEquals("/channels/1013531/messages/M1/reactions/1/203", put.getPath());

        enqueueNoContent();
        api.removeReactionAsync("1013531", "M1", 1, "203").join();
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals("/channels/1013531/messages/M1/reactions/1/203", delete.getPath());

        server.enqueue(new MockResponse().setBody("{\"users\":[{\"id\":\"U1\",\"username\":\"n\",\"avatar\":\"a\"}],\"cookie\":\"c2\",\"is_end\":false}"));
        ReactionUsersResult page = api.getReactionUsersAsync("1013531", "M1", 1, "203", null, 30).join();
        RecordedRequest get = server.takeRequest();
        assertEquals("GET", get.getMethod());
        assertEquals("/channels/1013531/messages/M1/reactions/1/203?limit=30", get.getPath());
        assertEquals("c2", page.getCookie());
        assertEquals(1, page.getUsers().size());
    }
}
