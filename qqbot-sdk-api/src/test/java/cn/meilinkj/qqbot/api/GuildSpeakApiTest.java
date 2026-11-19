package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.GuildMuteRequest;
import cn.meilinkj.qqbot.api.response.GuildMessageSetting;
import cn.meilinkj.qqbot.api.response.GuildMuteResult;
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
 * 频道发言管理接口路径、请求体与状态码测试，对齐官方「服务端接口/频道管理/发言管理」4 个端点。
 */
class GuildSpeakApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private GuildSpeakApi api;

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
        api = new GuildSpeakApi(http);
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

    private void enqueueNoContent() {
        server.enqueue(new MockResponse().setResponseCode(204));
    }

    @Test
    void messageSettingQueryPathAndFields() throws Exception {
        enqueueOk("{\"disable_create_dm\":true,\"disable_push_msg\":false,"
                + "\"channel_ids\":[\"1146313\",\"2651849\",\"2651149\"],\"channel_push_max_num\":12}");
        GuildMessageSetting setting = api.getMessageSetting("G100");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/guilds/G100/message/setting", request.getPath());
        assertEquals(Boolean.TRUE, setting.getDisableCreateDm());
        assertEquals(Boolean.FALSE, setting.getDisablePushMsg());
        assertEquals(List.of("1146313", "2651849", "2651149"), setting.getChannelIds());
        assertEquals(12, setting.getChannelPushMaxNum().intValue());
        assertThrows(IllegalArgumentException.class, () -> api.getMessageSetting(" "));
    }

    @Test
    void muteAllUsesSamePatchPathWithoutUserIdsAndReturns204() throws Exception {
        enqueueNoContent();
        api.muteAll("G100", GuildMuteRequest.muteSeconds("120"));
        server.takeRequest();
        RecordedRequest patch = server.takeRequest();
        assertEquals("PATCH", patch.getMethod());
        assertEquals("/guilds/G100/mute", patch.getPath());
        JsonNode body = JsonUtil.tree(patch.getBody().readUtf8());
        // 官方两个时长字段都是 string（含秒数）
        assertTrue(body.get("mute_seconds").isTextual());
        assertEquals("120", body.get("mute_seconds").asText());
        assertFalse(body.has("mute_end_timestamp"));
        assertFalse(body.has("user_ids"));

        enqueueNoContent();
        api.muteAll("G100", GuildMuteRequest.muteUntil("1641916800"));
        RecordedRequest until = server.takeRequest();
        assertEquals("1641916800", JsonUtil.tree(until.getBody().readUtf8()).get("mute_end_timestamp").asText());

        enqueueNoContent();
        api.muteAll("G100", GuildMuteRequest.unmute());
        RecordedRequest unmute = server.takeRequest();
        assertEquals("0", JsonUtil.tree(unmute.getBody().readUtf8()).get("mute_seconds").asText());

        // 全员禁言与批量禁言同路径，靠 user_ids 区分
        assertThrows(IllegalArgumentException.class,
                () -> api.muteAll("G100", GuildMuteRequest.muteSeconds("120").setUserIds(List.of("U1"))));
        assertThrows(IllegalArgumentException.class, () -> api.muteAll("G100", new GuildMuteRequest()));
    }

    @Test
    void muteMemberUsesMemberPatchPathAndReturns204() throws Exception {
        enqueueNoContent();
        api.muteMember("G100", "U1", GuildMuteRequest.muteSeconds("300"));
        server.takeRequest();
        RecordedRequest patch = server.takeRequest();
        assertEquals("PATCH", patch.getMethod());
        assertEquals("/guilds/G100/members/U1/mute", patch.getPath());
        JsonNode body = JsonUtil.tree(patch.getBody().readUtf8());
        assertEquals("300", body.get("mute_seconds").asText());
        assertFalse(body.has("user_ids"));

        enqueueNoContent();
        api.muteMember("G100", "U1", GuildMuteRequest.unmute());
        RecordedRequest unmute = server.takeRequest();
        assertEquals("0", JsonUtil.tree(unmute.getBody().readUtf8()).get("mute_seconds").asText());

        assertThrows(IllegalArgumentException.class, () -> api.muteMember("G100", " ", GuildMuteRequest.unmute()));
        assertThrows(IllegalArgumentException.class,
                () -> api.muteMember("G100", "U1", GuildMuteRequest.muteSeconds("1").setUserIds(List.of("U2"))));
    }

    @Test
    void batchMuteRequiresUserIdsAndReturns200WithUserIds() throws Exception {
        enqueueOk("{\"user_ids\":[\"1201318637970874066\"]}");
        GuildMuteResult result = api.muteMembers("G100",
                GuildMuteRequest.muteSeconds("120").setUserIds(List.of("1201318637970874066", "1201318637970874067")));
        server.takeRequest();
        RecordedRequest patch = server.takeRequest();
        assertEquals("PATCH", patch.getMethod());
        assertEquals("/guilds/G100/mute", patch.getPath());
        JsonNode body = JsonUtil.tree(patch.getBody().readUtf8());
        assertEquals("120", body.get("mute_seconds").asText());
        assertEquals(2, body.get("user_ids").size());
        assertEquals("1201318637970874066", body.get("user_ids").get(0).asText());
        // 官方示例：请求 2 个 id，响应只回显成功的 1 个
        assertEquals(List.of("1201318637970874066"), result.getUserIds());

        assertThrows(IllegalArgumentException.class,
                () -> api.muteMembers("G100", GuildMuteRequest.muteSeconds("120")));
        assertThrows(IllegalArgumentException.class,
                () -> api.muteMembers("G100", GuildMuteRequest.muteSeconds("120").setUserIds(List.of())));
    }

    @Test
    void asyncVariantsHitSamePaths() throws Exception {
        enqueueOk("{\"disable_create_dm\":false,\"disable_push_msg\":true,\"channel_ids\":[],\"channel_push_max_num\":3}");
        GuildMessageSetting setting = api.getMessageSettingAsync("G100").join();
        server.takeRequest();
        assertEquals("/guilds/G100/message/setting", server.takeRequest().getPath());
        assertEquals(Boolean.TRUE, setting.getDisablePushMsg());

        enqueueNoContent();
        api.muteAllAsync("G100", GuildMuteRequest.unmute()).join();
        RecordedRequest muteAll = server.takeRequest();
        assertEquals("PATCH", muteAll.getMethod());
        assertEquals("/guilds/G100/mute", muteAll.getPath());

        enqueueNoContent();
        api.muteMemberAsync("G100", "U9", GuildMuteRequest.muteUntil("1641916800")).join();
        assertEquals("/guilds/G100/members/U9/mute", server.takeRequest().getPath());

        enqueueOk("{\"user_ids\":[]}");
        GuildMuteResult empty = api.muteMembersAsync("G100",
                GuildMuteRequest.unmute().setUserIds(List.of("U1"))).join();
        RecordedRequest batch = server.takeRequest();
        assertEquals("PATCH", batch.getMethod());
        assertEquals("/guilds/G100/mute", batch.getPath());
        assertEquals(0, empty.getUserIds().size());
    }
}
