package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.ChannelPermissionUpdateRequest;
import cn.meilinkj.qqbot.api.response.ChannelPermissions;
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

/**
 * 子频道权限接口路径、add/remove 双位掩码请求体与 204 空响应测试，对齐官方 4 个端点。
 */
class ChannelPermissionApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private ChannelPermissionApi api;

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
        api = new ChannelPermissionApi(http);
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
    void getUserPermissionsParsesDecimalBitmaskString() throws Exception {
        enqueueOk("{\"channel_id\":\"123456\",\"user_id\":\"112233\",\"permissions\":\"4\"}");
        ChannelPermissions permissions = api.getUserPermissions("123456", "112233");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/channels/123456/members/112233/permissions", request.getPath());
        assertEquals("123456", permissions.getChannelId());
        assertEquals("112233", permissions.getUserId());
        assertNull(permissions.getRoleId());
        assertEquals("4", permissions.getPermissions());


        enqueueOk("{\"channel_id\":\"123456\",\"user_id\":\"112233\",\"permissions\":\"28671\"}");
        assertEquals("28671", api.getUserPermissionsAsync("123456", "112233").join().getPermissions());

        assertThrows(IllegalArgumentException.class, () -> api.getUserPermissions("123456", " "));
    }

    @Test
    void updateUserPermissionsPutsAddRemoveBitmasksAndReturns204() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.updateUserPermissions("123456", "112233", ChannelPermissionUpdateRequest.of("1", "4"));
        server.takeRequest();
        RecordedRequest put = server.takeRequest();
        assertEquals("PUT", put.getMethod());
        assertEquals("/channels/123456/members/112233/permissions", put.getPath());
        JsonNode body = JsonUtil.tree(put.getBody().readUtf8());
        assertEquals("1", body.get("add").asText());
        assertEquals("4", body.get("remove").asText());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.updateUserPermissionsAsync("123456", "112233",
                new ChannelPermissionUpdateRequest().setAdd(String.valueOf(ChannelPermissionApi.PERMISSION_SPEAK)))
                .join();
        JsonNode asyncBody = JsonUtil.tree(server.takeRequest().getBody().readUtf8());
        assertEquals("4", asyncBody.get("add").asText());
        assertNull(asyncBody.get("remove"));

        assertThrows(NullPointerException.class,
                () -> api.updateUserPermissions("123456", "112233", null));
    }

    @Test
    void getRolePermissionsParsesRoleIdShape() throws Exception {
        enqueueOk("{\"channel_id\":\"123456\",\"role_id\":\"112233\",\"permissions\":\"5\"}");
        ChannelPermissions permissions = api.getRolePermissions("123456", "112233");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/channels/123456/roles/112233/permissions", request.getPath());
        assertEquals("112233", permissions.getRoleId());
        assertNull(permissions.getUserId());
        assertEquals("5", permissions.getPermissions());

        enqueueOk("{\"channel_id\":\"123456\",\"role_id\":\"112233\",\"permissions\":\"5\"}");
        assertEquals("5", api.getRolePermissionsAsync("123456", "112233").join().getPermissions());
    }

    @Test
    void updateRolePermissionsPutsBitmaskBodyAndReturns204() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        api.updateRolePermissions("123456", "112233", ChannelPermissionUpdateRequest.of("1", "4"));
        server.takeRequest();
        RecordedRequest put = server.takeRequest();
        assertEquals("PUT", put.getMethod());
        assertEquals("/channels/123456/roles/112233/permissions", put.getPath());
        JsonNode body = JsonUtil.tree(put.getBody().readUtf8());
        assertEquals("1", body.get("add").asText());
        assertEquals("4", body.get("remove").asText());

        server.enqueue(new MockResponse().setResponseCode(204));
        api.updateRolePermissionsAsync("123456", "112233", ChannelPermissionUpdateRequest.of("0", "0")).join();
        assertEquals("PUT", server.takeRequest().getMethod());

        assertThrows(IllegalArgumentException.class,
                () -> api.updateRolePermissions("123456", "", ChannelPermissionUpdateRequest.of("1", "0")));
    }
}
