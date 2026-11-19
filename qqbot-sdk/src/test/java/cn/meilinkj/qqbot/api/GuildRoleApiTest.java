package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.GuildMemberRoleRequest;
import cn.meilinkj.qqbot.api.request.GuildRoleRequest;
import cn.meilinkj.qqbot.api.response.GuildRoles;
import cn.meilinkj.qqbot.api.response.Role;
import cn.meilinkj.qqbot.api.response.RoleCreateResult;
import cn.meilinkj.qqbot.api.response.RoleUpdateResult;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 频道身份组接口路径、请求体（含 role_id=5 的 channel 请求体）与响应解析测试，对齐官方 6 个端点。
 */
class GuildRoleApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private GuildRoleApi api;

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
        api = new GuildRoleApi(http);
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
    void guildRolesListParsesColorAsUint32Decimal() throws Exception {
        enqueueOk("{\"guild_id\":\"123456\",\"roles\":["
                + "{\"id\":\"4\",\"name\":\"创建者\",\"color\":4294927682,\"hoist\":1,\"number\":1,\"member_limit\":1},"
                + "{\"id\":\"2\",\"name\":\"管理员\",\"color\":4280276644,\"hoist\":1,\"number\":5,\"member_limit\":50}],"
                + "\"role_num_limit\":\"30\"}");
        GuildRoles roles = api.getGuildRoles("123456");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/guilds/123456/roles", request.getPath());
        assertEquals("123456", roles.getGuildId());
        assertEquals("30", roles.getRoleNumLimit());
        assertEquals(2, roles.getRoles().size());
        // ARGB 转十进制超过 Integer.MAX_VALUE，必须用 Long 承载
        assertEquals(4294927682L, roles.getRoles().get(0).getColor().longValue());
        assertEquals(Role.DEFAULT_ROLE_OWNER, roles.getRoles().get(0).getId());
        assertEquals(50, roles.getRoles().get(1).getMemberLimit().intValue());

        enqueueOk("{\"guild_id\":\"123456\",\"roles\":[],\"role_num_limit\":\"30\"}");
        assertEquals(0, api.getGuildRolesAsync("123456").join().getRoles().size());

        assertThrows(IllegalArgumentException.class, () -> api.getGuildRoles(" "));
    }

    @Test
    void createAndUpdateRoleBodiesAndResponses() throws Exception {
        enqueueOk("{\"role_id\":\"10177739\",\"role\":{\"id\":\"10177739\",\"name\":\"test\","
                + "\"color\":99999,\"hoist\":1,\"number\":0,\"member_limit\":2000}}");
        RoleCreateResult created = api.createGuildRole("G100", GuildRoleRequest.of("test", 99999L, 1));
        server.takeRequest();
        RecordedRequest post = server.takeRequest();
        assertEquals("POST", post.getMethod());
        assertEquals("/guilds/G100/roles", post.getPath());
        JsonNode postBody = JsonUtil.tree(post.getBody().readUtf8());
        assertEquals("test", postBody.get("name").asText());
        assertEquals(99999, postBody.get("color").asLong());
        assertEquals(1, postBody.get("hoist").asInt());
        assertEquals("10177739", created.getRoleId());
        assertEquals(2000, created.getRole().getMemberLimit().intValue());

        enqueueOk("{\"guild_id\":\"3489223429684602178\",\"role_id\":\"10177739\",\"role\":"
                + "{\"id\":\"10177739\",\"name\":\"test\",\"color\":99999,\"hoist\":1,\"number\":1,\"member_limit\":2000}}");
        RoleUpdateResult updated = api.updateGuildRole("3489223429684602178", "10177739",
                new GuildRoleRequest().setName("test"));
        RecordedRequest patch = server.takeRequest();
        assertEquals("PATCH", patch.getMethod());
        assertEquals("/guilds/3489223429684602178/roles/10177739", patch.getPath());
        JsonNode patchBody = JsonUtil.tree(patch.getBody().readUtf8());
        assertEquals("test", patchBody.get("name").asText());
        // 局部更新：未传的字段不出现在请求体里
        assertTrue(patchBody.size() == 1);
        assertNull(patchBody.get("color"));
        assertEquals("3489223429684602178", updated.getGuildId());
        assertEquals("test", updated.getRole().getName());

        enqueueOk("{\"role_id\":\"10177740\",\"role\":{\"id\":\"10177740\"}}");
        assertEquals("10177740",
                api.createGuildRoleAsync("G100", new GuildRoleRequest().setColor(4278241177L)).join().getRoleId());
        JsonNode colorBody = JsonUtil.tree(server.takeRequest().getBody().readUtf8());
        assertEquals(4278241177L, colorBody.get("color").asLong());

        assertThrows(NullPointerException.class, () -> api.createGuildRole("G100", null));
        assertThrows(NullPointerException.class, () -> api.updateGuildRole("G100", "1", null));
        assertThrows(IllegalArgumentException.class, () -> api.updateGuildRole("G100", "", GuildRoleRequest.of("n", 1L, 1)));
    }

    @Test
    void deleteGuildRoleHasNoBodyAndReturns204() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteGuildRole("123456", "112233");
        server.takeRequest();
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals("/guilds/123456/roles/112233", delete.getPath());
        assertEquals(0, delete.getBodySize());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.deleteGuildRoleAsync("123456", "112233").join();
        assertEquals("DELETE", server.takeRequest().getMethod());
    }

    @Test
    void addRoleMemberPutsChannelBodyForSubChannelAdmin() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.addRoleMember("123456", "112233", Role.DEFAULT_ROLE_CHANNEL_ADMIN,
                GuildMemberRoleRequest.ofChannel("1744939"));
        server.takeRequest();
        RecordedRequest put = server.takeRequest();
        assertEquals("PUT", put.getMethod());
        assertEquals("/guilds/123456/members/112233/roles/5", put.getPath());
        assertEquals("1744939",
                JsonUtil.tree(put.getBody().readUtf8()).path("channel").path("id").asText());

        // 普通身份组不传 channel：请求体为空对象
        server.enqueue(new MockResponse().setResponseCode(204));
        api.addRoleMember("123456", "112233", "10177739");
        RecordedRequest plain = server.takeRequest();
        assertEquals("/guilds/123456/members/112233/roles/10177739", plain.getPath());
        assertEquals("{}", JsonUtil.tree(plain.getBody().readUtf8()).toString());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.addRoleMemberAsync("123456", "112233", "10177739", null).join();
        assertEquals("PUT", server.takeRequest().getMethod());

        assertThrows(IllegalArgumentException.class, () -> api.addRoleMember("123456", "", "5"));
    }

    @Test
    void removeRoleMemberDeletesWithOptionalChannelBody() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.removeRoleMember("123456", "112233", "445566");
        server.takeRequest();
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals("/guilds/123456/members/112233/roles/445566", delete.getPath());
        assertEquals(0, delete.getBodySize());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.removeRoleMember("123456", "112233", Role.DEFAULT_ROLE_CHANNEL_ADMIN,
                GuildMemberRoleRequest.ofChannel("1744939"));
        RecordedRequest withBody = server.takeRequest();
        assertEquals("DELETE", withBody.getMethod());
        assertEquals("/guilds/123456/members/112233/roles/5", withBody.getPath());
        assertEquals("1744939",
                JsonUtil.tree(withBody.getBody().readUtf8()).path("channel").path("id").asText());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.removeRoleMemberAsync("123456", "112233", "445566", null).join();
        assertEquals("DELETE", server.takeRequest().getMethod());
    }
}
