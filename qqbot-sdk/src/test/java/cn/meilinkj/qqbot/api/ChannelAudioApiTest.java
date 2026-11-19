package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.AudioControl;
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
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 音频控制与麦位接口测试：对齐官方「内容管理/音频」3 个端点。
 * 重点校验：audio_control 无 control_type、status 数字 0-3；上/下麦请求体与响应体均为空对象 {}（非 204）。
 */
class ChannelAudioApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private ChannelAudioApi api;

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
        api = new ChannelAudioApi(http);
        server.enqueue(new MockResponse().setBody("{\"access_token\":\"T1\",\"expires_in\":\"7200\"}"));
    }

    @AfterEach
    void tearDown() throws IOException {
        http.shutdown();
        server.shutdown();
    }

    private void enqueueEmptyObject() {
        server.enqueue(new MockResponse().setBody("{}"));
    }

    @Test
    void audioControlPlaySendsUrlTextAndNumericStatus() throws Exception {
        enqueueEmptyObject();
        api.audioControl("C1", AudioControl.play("http://example.com/a.mp3", "简单爱-周杰伦"));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/channels/C1/audio", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        assertEquals("http://example.com/a.mp3", body.get("audio_url").asText());
        assertEquals("简单爱-周杰伦", body.get("text").asText());
        assertEquals(0, body.get("status").asInt());
        // 官方 api-v2 无 control_type 字段（v1 旧叫法）
        assertFalse(body.has("control_type"));
    }

    @Test
    void audioControlPauseOmitsUrlAndText() throws Exception {
        enqueueEmptyObject();
        api.audioControl("C1", AudioControl.pause());
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        // 官方约定：audio_url/text 仅 status=0 时传，其他操作不传
        assertEquals(1, body.get("status").asInt());
        assertFalse(body.has("audio_url"));
        assertFalse(body.has("text"));

        enqueueEmptyObject();
        api.audioControl("C1", AudioControl.resume());
        assertEquals(2, JsonUtil.tree(server.takeRequest().getBody().readUtf8()).get("status").asInt());

        enqueueEmptyObject();
        api.audioControl("C1", AudioControl.stop());
        assertEquals(3, JsonUtil.tree(server.takeRequest().getBody().readUtf8()).get("status").asInt());

        assertThrows(IllegalArgumentException.class, () -> api.audioControl(" ", AudioControl.stop()));
    }

    @Test
    void putMicSendsAndReturnsEmptyObject() throws Exception {
        enqueueEmptyObject();
        api.putMic("C1");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("PUT", request.getMethod());
        assertEquals("/channels/C1/mic", request.getPath());
        // 官方示例请求体为空对象 {}
        assertEquals("{}", request.getBody().readUtf8());
    }

    @Test
    void deleteMicSendsAndReturnsEmptyObjectNot204() throws Exception {
        enqueueEmptyObject();
        api.deleteMic("C1");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals("/channels/C1/mic", request.getPath());
        assertEquals("{}", request.getBody().readUtf8());

        assertThrows(IllegalArgumentException.class, () -> api.deleteMic(" "));
    }
}
