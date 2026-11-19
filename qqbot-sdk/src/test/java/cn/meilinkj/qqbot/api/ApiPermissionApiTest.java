package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.ApiPermissionDemandRequest;
import cn.meilinkj.qqbot.api.response.APIPermission;
import cn.meilinkj.qqbot.api.response.APIPermissionDemand;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 接口授权管理接口路径、请求体与响应解析测试，对齐官方「服务端接口/频道模块/接口授权管理」2 个端点。
 */
class ApiPermissionApiTest {

    private MockWebServer server;
    private HttpApiClient http;
    private ApiPermissionApi api;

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
        api = new ApiPermissionApi(http);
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
    void apiPermissionsParsesApisArrayShape() throws Exception {
        enqueueOk("{\"apis\":["
                + "{\"path\":\"/guilds/{guild_id}/members/{user_id}\",\"method\":\"GET\",\"desc\":\"获取当前频道成员信息\",\"auth_status\":0},"
                + "{\"path\":\"/channels/{channel_id}/messages\",\"method\":\"POST\",\"desc\":\"创建消息\",\"auth_status\":1}"
                + "]}");
        List<APIPermission> permissions = api.getApiPermissions("G100");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/guilds/G100/api_permission", request.getPath());
        assertEquals(2, permissions.size());
        APIPermission first = permissions.get(0);
        assertEquals("/guilds/{guild_id}/members/{user_id}", first.getPath());
        assertEquals("GET", first.getMethod());
        assertEquals("获取当前频道成员信息", first.getDesc());
        assertFalse(first.isAuthorized());
        assertTrue(permissions.get(1).isAuthorized());
        assertThrows(IllegalArgumentException.class, () -> api.getApiPermissions(" "));
    }

    @Test
    void apiPermissionsToleratesEmptyAndArrayRoot() throws Exception {
        enqueueOk("{\"apis\":[]}");
        assertEquals(0, api.getApiPermissions("G100").size());
        server.takeRequest();

        enqueueOk("[]");
        assertEquals(0, api.getApiPermissions("G100").size());
        server.takeRequest();

        enqueueOk("{}");
        assertEquals(0, api.getApiPermissions("G100").size());
    }

    @Test
    void demandBodyMatchesOfficialFieldsAndParsesResponse() throws Exception {
        enqueueOk("{\"guild_id\":\"xxxxxx\",\"channel_id\":\"123456\","
                + "\"api_identify\":{\"path\":\"/guilds/{guild_id}\",\"method\":\"GET\"},"
                + "\"title\":\"王者机器人申请授权频道信息接口权限\","
                + "\"desc\":\"申请权限后才能正常使用机器人显示频道信息功能\"}");
        ApiPermissionDemandRequest request = ApiPermissionDemandRequest
                .of("123456", "/guilds/{guild_id}", "GET")
                .setDesc("显示频道信息");
        APIPermissionDemand demand = api.createApiPermissionDemand("G100", request);
        server.takeRequest();
        RecordedRequest recorded = server.takeRequest();
        assertEquals("POST", recorded.getMethod());
        assertEquals("/guilds/G100/api_permission/demand", recorded.getPath());
        JsonNode body = JsonUtil.tree(recorded.getBody().readUtf8());
        assertEquals("123456", body.get("channel_id").asText());
        assertEquals("/guilds/{guild_id}", body.get("api_identify").get("path").asText());
        assertEquals("GET", body.get("api_identify").get("method").asText());
        assertEquals("显示频道信息", body.get("desc").asText());
        assertEquals("xxxxxx", demand.getGuildId());
        assertEquals("123456", demand.getChannelId());
        assertEquals("/guilds/{guild_id}", demand.getApiIdentify().getPath());
        assertEquals("王者机器人申请授权频道信息接口权限", demand.getTitle());
        assertEquals("申请权限后才能正常使用机器人显示频道信息功能", demand.getDesc());

        assertThrows(NullPointerException.class,
                () -> api.createApiPermissionDemand("G100", null));
    }

    @Test
    void demandAsyncHitsSamePath() throws Exception {
        enqueueOk("{\"guild_id\":\"G100\",\"channel_id\":\"C1\","
                + "\"api_identify\":{\"path\":\"/guilds/{guild_id}\",\"method\":\"GET\"},\"title\":\"t\",\"desc\":\"d\"}");
        APIPermissionDemand demand;
        try {
            demand = api.createApiPermissionDemandAsync("G100",
                    ApiPermissionDemandRequest.of("C1", "/guilds/{guild_id}", "GET")).get();
        } catch (InterruptedException | ExecutionException e) {
            throw new AssertionError(e);
        }
        server.takeRequest();
        RecordedRequest recorded = server.takeRequest();
        assertEquals("POST", recorded.getMethod());
        assertEquals("/guilds/G100/api_permission/demand", recorded.getPath());
        assertEquals("t", demand.getTitle());
    }
}
