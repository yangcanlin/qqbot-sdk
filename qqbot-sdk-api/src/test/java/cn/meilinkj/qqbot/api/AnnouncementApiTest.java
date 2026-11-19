package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.GuildAnnouncementRequest;
import cn.meilinkj.qqbot.api.response.GuildAnnouncement;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 频道公告接口路径、请求体与状态码测试，对齐官方「创建频道公告 / 删除频道公告」2 个端点。
 */
class AnnouncementApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private AnnouncementApi api;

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
        api = new AnnouncementApi(http);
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
    void createMessageAnnouncementBodyAndResponse() throws Exception {
        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"123456\",\"message_id\":\"MSG1\","
                + "\"announces_type\":0,\"recommend_channels\":[]}");
        GuildAnnouncement created = api.createAnnouncement("G100",
                GuildAnnouncementRequest.message("123456", "MSG1"));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/guilds/G100/announces", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        assertEquals("123456", body.get("channel_id").asText());
        assertEquals("MSG1", body.get("message_id").asText());
        assertFalse(body.has("recommend_channels"));
        assertFalse(body.has("announces_type"));
        assertEquals("G100", created.getGuildId());
        assertEquals("123456", created.getChannelId());
        assertEquals("MSG1", created.getMessageId());
        assertEquals(0, created.getAnnouncesType().intValue());
        assertTrue(created.getRecommendChannels().isEmpty());
    }

    @Test
    void createRecommendChannelAnnouncementReplacesListAndCapsAtThree() throws Exception {
        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"\",\"message_id\":\"\",\"announces_type\":1,"
                + "\"recommend_channels\":[{\"channel_id\":\"C1\",\"introduce\":\"推荐语\"},{\"channel_id\":\"C2\",\"introduce\":\"推荐语2\"}]}");
        GuildAnnouncement created = api.createAnnouncement("G100", GuildAnnouncementRequest.recommendChannels(1,
                List.of(new GuildAnnouncementRequest.RecommendChannel("C1", "推荐语"),
                        new GuildAnnouncementRequest.RecommendChannel("C2", "推荐语2"))));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/guilds/G100/announces", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        // 官方：推荐子频道类型公告 message_id 置空（NON_NULL 序列化，未设置即不出现）
        assertFalse(body.has("message_id"));
        assertEquals(1, body.get("announces_type").asInt());
        assertEquals(2, body.get("recommend_channels").size());
        assertEquals("C1", body.get("recommend_channels").get(0).get("channel_id").asText());
        assertEquals("推荐语", body.get("recommend_channels").get(0).get("introduce").asText());
        assertEquals(2, created.getRecommendChannels().size());
        assertEquals("推荐语2", created.getRecommendChannels().get(1).getIntroduce());

        assertThrows(IllegalArgumentException.class, () -> GuildAnnouncementRequest.recommendChannels(1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> GuildAnnouncementRequest.recommendChannels(1,
                List.of(new GuildAnnouncementRequest.RecommendChannel("C1", "a"),
                        new GuildAnnouncementRequest.RecommendChannel("C2", "b"),
                        new GuildAnnouncementRequest.RecommendChannel("C3", "c"),
                        new GuildAnnouncementRequest.RecommendChannel("C4", "d"))));
        assertThrows(IllegalArgumentException.class, () -> GuildAnnouncementRequest.message(" ", "MSG1"));
    }

    @Test
    void deleteAnnouncementReturns204AndSupportsAllSentinel() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteAnnouncement("G100", "112233");
        server.takeRequest();
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals("/guilds/G100/announces/112233", delete.getPath());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteRecommendChannelAnnouncements("G100");
        RecordedRequest all = server.takeRequest();
        assertEquals("DELETE", all.getMethod());
        assertEquals("/guilds/G100/announces/all", all.getPath());

        assertThrows(IllegalArgumentException.class, () -> api.deleteAnnouncement("G100", " "));
        assertThrows(IllegalArgumentException.class, () -> api.deleteAnnouncement(" ", "MSG1"));
    }

    @Test
    void asyncVariantsHitSamePaths() throws Exception {
        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"123456\",\"message_id\":\"MSG1\",\"announces_type\":0}");
        GuildAnnouncement created = api.createAnnouncementAsync("G100",
                GuildAnnouncementRequest.message("123456", "MSG1")).join();
        server.takeRequest();
        RecordedRequest post = server.takeRequest();
        assertEquals("POST", post.getMethod());
        assertEquals("/guilds/G100/announces", post.getPath());
        assertEquals("MSG1", created.getMessageId());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteAnnouncementAsync("G100", "all").join();
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals("/guilds/G100/announces/all", delete.getPath());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteRecommendChannelAnnouncementsAsync("G100").join();
        assertEquals("/guilds/G100/announces/all", server.takeRequest().getPath());
    }
}
