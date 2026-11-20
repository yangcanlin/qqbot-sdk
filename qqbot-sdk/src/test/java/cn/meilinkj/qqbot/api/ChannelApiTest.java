package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.ChannelMessageRequest;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import cn.meilinkj.qqbot.core.model.channel.Message;
import cn.meilinkj.qqbot.core.model.channel.MessageReference;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 频道消息接口测试，重点覆盖官方 multipart 直传图片形态：
 * POST /channels/{channel_id}/messages 携带 file_image 文件部分，其余字段为表单字段（对象/数组按 JSON 字符串下发）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/message/send.html">发送频道消息</a>
 */
class ChannelApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private ChannelApi api;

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
        api = new ChannelApi(http);
        server.enqueue(new MockResponse().setBody("{\"access_token\":\"T1\",\"expires_in\":\"7200\"}"));
    }

    @AfterEach
    void tearDown() throws IOException {
        http.shutdown();
        server.shutdown();
    }

    private void enqueueMessage() {
        server.enqueue(new MockResponse().setBody("{\"id\":\"MSG1\",\"channel_id\":\"CH1\",\"content\":\"已发送\"}"));
    }

    @Test
    void sendImageFileBuildsMultipartWithJsonStringObjectFields() throws Exception {
        enqueueMessage();
        ChannelMessageRequest request = new ChannelMessageRequest()
                .setContent("看图")
                .setMsgId("MSG0")
                .setMessageReference(new MessageReference().setMessageId("MSG0"));

        Message sent = api.sendImageFile("CH1", "a.png", "PNGDATA".getBytes(StandardCharsets.UTF_8), request);
        assertEquals("MSG1", sent.getId());

        server.takeRequest();
        RecordedRequest recorded = server.takeRequest();
        assertEquals("POST", recorded.getMethod());
        assertEquals("/channels/CH1/messages", recorded.getPath());
        assertTrue(recorded.getHeader("Content-Type").startsWith("multipart/form-data"));

        String body = recorded.getBody().readUtf8();
        assertTrue(body.contains("name=\"content\""), body);
        assertTrue(body.contains("看图"), body);
        assertTrue(body.contains("name=\"msg_id\""), body);
        // 对象字段按官方约定序列化为 JSON 字符串表单字段
        assertTrue(body.contains("name=\"message_reference\""), body);
        assertTrue(body.contains("{\"message_id\":\"MSG0\"}"), body);
        assertTrue(body.contains("name=\"file_image\"; filename=\"a.png\""), body);
        assertTrue(body.contains("Content-Type: application/octet-stream"), body);
        assertTrue(body.contains("PNGDATA"), body);
        // 未设置的字段不下发，避免官方「字段为空」校验误判
        assertFalse(body.contains("name=\"ark\""), body);
    }

    @Test
    void sendImageFileWithoutRequestSendsOnlyFilePart() throws Exception {
        enqueueMessage();
        api.sendImageFile("CH1", "b.jpg", new byte[]{1, 2, 3}, null);

        server.takeRequest();
        RecordedRequest recorded = server.takeRequest();
        String body = recorded.getBody().readUtf8();
        assertTrue(body.contains("name=\"file_image\"; filename=\"b.jpg\""), body);
        assertFalse(body.contains("name=\"content\""), body);
    }

    @Test
    void sendImageFileRejectsMissingArguments() {
        assertThrows(NullPointerException.class,
                () -> api.sendImageFile(null, "a.png", new byte[]{1}, null));
        assertThrows(NullPointerException.class,
                () -> api.sendImageFile("CH1", null, new byte[]{1}, null));
        assertThrows(NullPointerException.class,
                () -> api.sendImageFile("CH1", "a.png", null, null));
    }
}
