package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.response.PinsMessage;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 精华消息接口路径与响应解析测试，对齐官方「服务端接口/频道管理/内容管理/精华消息」3 个端点。
 */
class PinApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private PinApi api;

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
        api = new PinApi(http);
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
    void addPinUsesPutWithoutBodyAndReturnsAllMessageIds() throws Exception {
        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"C1\",\"message_ids\":[\"M0\",\"M1\"]}");
        PinsMessage pins = api.addPin("C1", "M1");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("PUT", request.getMethod());
        assertEquals("/channels/C1/pins/M1", request.getPath());
        // 官方参数全在路径中，无请求体
        assertEquals("", request.getBody().readUtf8());
        assertEquals("G100", pins.getGuildId());
        assertEquals(List.of("M0", "M1"), pins.getMessageIds());

        assertThrows(IllegalArgumentException.class, () -> api.addPin("C1", " "));
        assertThrows(IllegalArgumentException.class, () -> api.addPin(" ", "M1"));
    }

    @Test
    void removePinReturns204AndSupportsAllSentinel() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.removePin("C1", "112233");
        server.takeRequest();
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals("/channels/C1/pins/112233", delete.getPath());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.removeAllPins("C1");
        RecordedRequest all = server.takeRequest();
        assertEquals("DELETE", all.getMethod());
        assertEquals("/channels/C1/pins/all", all.getPath());
    }

    @Test
    void getPinsHasNoPagingParams() throws Exception {
        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"C1\",\"message_ids\":[]}");
        PinsMessage pins = api.getPins("C1");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/channels/C1/pins", request.getPath());
        assertEquals(20, PinApi.MAX_PINS);
        assertEquals("all", PinApi.MESSAGE_ID_ALL);
        assertEquals(0, pins.getMessageIds().size());
    }

    @Test
    void asyncVariantsHitSamePaths() throws Exception {
        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"C1\",\"message_ids\":[\"M1\"]}");
        PinsMessage added = api.addPinAsync("C1", "M1").join();
        server.takeRequest();
        assertEquals("/channels/C1/pins/M1", server.takeRequest().getPath());
        assertEquals(List.of("M1"), added.getMessageIds());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.removePinAsync("C1", "M1").join();
        assertEquals("/channels/C1/pins/M1", server.takeRequest().getPath());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.removeAllPinsAsync("C1").join();
        assertEquals("/channels/C1/pins/all", server.takeRequest().getPath());

        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"C1\",\"message_ids\":[\"M1\",\"M2\"]}");
        PinsMessage pins = api.getPinsAsync("C1").join();
        assertEquals("/channels/C1/pins", server.takeRequest().getPath());
        assertEquals(2, pins.getMessageIds().size());
    }
}
