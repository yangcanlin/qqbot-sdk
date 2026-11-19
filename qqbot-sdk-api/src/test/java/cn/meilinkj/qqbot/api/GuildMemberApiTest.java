package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.GuildMemberDeleteRequest;
import cn.meilinkj.qqbot.core.model.channel.Member;
import cn.meilinkj.qqbot.api.response.Page;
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
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 频道成员接口路径、两套分页游标、请求体与响应解析测试，对齐官方「频道成员」5 个端点。
 */
class GuildMemberApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private GuildMemberApi api;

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
        api = new GuildMemberApi(http);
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
    void onlineNumsParsesNumberAndToleratesEmptyObject() throws Exception {
        enqueueOk("{\"online_nums\":1}");
        assertEquals(Integer.valueOf(1), api.getChannelOnlineNums("C1"));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/channels/C1/online_nums", request.getPath());

        // 官方说明「成功返回空对象」，无 online_nums 字段时返回 null
        enqueueOk("{}");
        assertNull(api.getChannelOnlineNums("C1"));

        enqueueOk("{\"online_nums\":5}");
        assertEquals(5, api.getChannelOnlineNumsAsync("C1").join().intValue());

        assertThrows(IllegalArgumentException.class, () -> api.getChannelOnlineNums(" "));
    }

    @Test
    void guildMembersUsesAfterCursorAndParsesArrayRoot() throws Exception {
        enqueueOk("[{\"user\":{\"id\":\"U1\",\"username\":\"甲\",\"avatar\":\"a\",\"bot\":false,"
                + "\"public_flags\":0,\"system\":false,\"union_openid\":\"o1\",\"union_user_account\":\"\"},"
                + "\"nick\":\"nick1\",\"roles\":[\"1\"],\"joined_at\":\"2021-12-09T15:53:41+08:00\","
                + "\"deaf\":false,\"mute\":false,\"pending\":false},"
                + "{\"user\":{\"id\":\"U2\",\"username\":\"乙\"},\"roles\":[\"4\"],"
                + "\"joined_at\":\"2021-12-02T15:19:00+08:00\"}]");
        List<Member> members = api.getGuildMembers("G100", "0", 2);
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/guilds/G100/members?after=0&limit=2", request.getPath());
        assertEquals(2, members.size());
        assertEquals("U1", members.get(0).getUser().getId());
        assertEquals("甲", members.get(0).getUser().getUsername());
        assertEquals(Boolean.FALSE, members.get(0).getUser().getBot());
        assertEquals(List.of("1"), members.get(0).getRoles());
        assertEquals("2021-12-09T15:53:41+08:00", members.get(0).getJoinedAt());
        assertEquals("U2", members.get(1).getUser().getId());

        // 空回包表示游标拉取结束
        enqueueOk("[]");
        assertTrue(api.getGuildMembers("G100", "U2", 2).isEmpty());
        server.takeRequest();

        enqueueOk("[{\"user\":{\"id\":\"U3\"}}]");
        assertEquals("U3", api.getGuildMembersAsync("G100", null, null).join().get(0).getUser().getId());
        RecordedRequest asyncRequest = server.takeRequest();
        assertEquals("/guilds/G100/members", asyncRequest.getPath());

        assertThrows(IllegalArgumentException.class, () -> api.getGuildMembers("G100", "0", 0));
        assertThrows(IllegalArgumentException.class, () -> api.getGuildMembers("G100", "0", 401));
        assertThrows(IllegalArgumentException.class, () -> api.getGuildMembers("", null, null));
    }

    @Test
    void roleMembersUsesStartIndexNextCursorPage() throws Exception {
        enqueueOk("{\"data\":[{\"user\":{\"id\":\"U1\",\"username\":\"甲\",\"avatar\":\"a\",\"bot\":false},"
                + "\"nick\":\"xxx\",\"joined_at\":\"2021-11-03T20:41:36+08:00\"}],\"next\":\"10\"}");
        Page<Member> page = api.getGuildRoleMembers("G100", "4", "0", 2);
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/guilds/G100/roles/4/members?start_index=0&limit=2", request.getPath());
        assertEquals(1, page.getItems().size());
        assertEquals("xxx", page.getItems().get(0).getNick());
        assertEquals("10", page.getNextCursor());
        assertTrue(page.hasNext());

        enqueueOk("{\"data\":[],\"next\":\"0\"}");
        Page<Member> last = api.getGuildRoleMembers("G100", "4");
        assertEquals(0, last.getItems().size());
        RecordedRequest firstPage = server.takeRequest();
        assertEquals("/guilds/G100/roles/4/members", firstPage.getPath());

        enqueueOk("{\"data\":[{\"user\":{\"id\":\"U2\"}}],\"next\":\"0\"}");
        Page<Member> asyncPage = api.getGuildRoleMembersAsync("G100", "4", "10", 1).join();
        assertEquals("U2", asyncPage.getItems().get(0).getUser().getId());
        assertEquals("/guilds/G100/roles/4/members?start_index=10&limit=1", server.takeRequest().getPath());

        assertThrows(IllegalArgumentException.class, () -> api.getGuildRoleMembers("G100", "4", "0", 401));
        assertThrows(IllegalArgumentException.class, () -> api.getGuildRoleMembers("G100", "", null, null));
    }

    @Test
    void memberDetailParsesOfficialSample() throws Exception {
        enqueueOk("{\"user\":{\"id\":\"2823701233424295228\",\"username\":\"xxx\","
                + "\"avatar\":\"https://qqchannel-profile-1251316161.file.myqcloud.com/xxxxxxx\","
                + "\"bot\":false,\"union_openid\":\"\",\"union_user_account\":\"\"},"
                + "\"nick\":\"\",\"roles\":[\"1\"],\"joined_at\":\"2021-12-05T14:08:29+08:00\"}");
        Member member = api.getGuildMember("G100", "112233");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/guilds/G100/members/112233", request.getPath());
        assertEquals("2823701233424295228", member.getUser().getId());
        assertEquals(List.of("1"), member.getRoles());
        assertTrue(member.getUser().getUnionOpenid().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> api.getGuildMember("G100", " "));
    }

    @Test
    void deleteMemberSendsOptionalBodyAndReturns204() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteGuildMember("G100", "112233",
                GuildMemberDeleteRequest.of(true, GuildMemberDeleteRequest.DELETE_ALL_MSG));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals("/guilds/G100/members/112233", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        assertTrue(body.get("add_blacklist").asBoolean());
        assertEquals(-1, body.get("delete_history_msg_days").asInt());

        // 不带请求体（官方默认值：不加黑名单、不撤回消息）
        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteGuildMember("G100", "112233");
        RecordedRequest noBody = server.takeRequest();
        assertEquals("DELETE", noBody.getMethod());
        assertEquals(0, noBody.getBodySize());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteGuildMemberAsync("G100", "112233",
                GuildMemberDeleteRequest.of(false, 7)).get();
        RecordedRequest asyncDelete = server.takeRequest();
        assertEquals("DELETE", asyncDelete.getMethod());
        JsonNode asyncBody = JsonUtil.tree(asyncDelete.getBody().readUtf8());
        assertFalse(asyncBody.get("add_blacklist").asBoolean());
        assertEquals(7, asyncBody.get("delete_history_msg_days").asInt());

        assertThrows(IllegalArgumentException.class,
                () -> GuildMemberDeleteRequest.of(true, 5));
        assertThrows(IllegalArgumentException.class, () -> api.deleteGuildMember("G100", ""));
    }
}
