package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.ScheduleRequest;
import cn.meilinkj.qqbot.api.response.Schedule;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日程接口路径、Query（since 毫秒）、schedule 包装请求体与响应解析测试，对齐官方「内容管理/日程」5 个端点。
 */
class ScheduleApiTest {

    /** 官方「获取频道日程列表」响应示例（顶层即数组）。 */
    private static final String SCHEDULE_JSON = "[{\"id\":\"S1\",\"name\":\"上王者\","
            + "\"start_timestamp\":\"1642076400000\",\"end_timestamp\":\"1642083600000\","
            + "\"creator\":{\"user\":{\"id\":\"U1\",\"username\":\"bot-name\",\"bot\":true},"
            + "\"nick\":\"\",\"joined_at\":\"2022-01-11T10:24:13+08:00\"},"
            + "\"jump_channel_id\":\"0\",\"remind_type\":\"0\"}]";

    private MockWebServer server;
    private HttpApiClient http;
    private ScheduleApi api;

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
        api = new ScheduleApi(http);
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
    void listSchedulesWithSinceMillisQueryAndArrayRoot() throws Exception {
        enqueueOk(SCHEDULE_JSON);
        List<Schedule> schedules = api.getSchedules("C1", 1642076400000L);
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/channels/C1/schedules?since=1642076400000", request.getPath());
        assertEquals(1, schedules.size());
        Schedule schedule = schedules.get(0);
        assertEquals("上王者", schedule.getName());
        // 官方时间戳字段是字符串类型毫秒
        assertEquals("1642076400000", schedule.getStartTimestamp());
        assertEquals("1642083600000", schedule.getEndTimestamp());
        assertEquals("0", schedule.getJumpChannelId());
        assertEquals("0", schedule.getRemindType());
        assertEquals("bot-name", schedule.getCreator().getUser().getUsername());
        assertEquals(Boolean.TRUE, schedule.getCreator().getUser().getBot());
        assertEquals("2022-01-11T10:24:13+08:00", schedule.getCreator().getJoinedAt());
    }

    @Test
    void listSchedulesWithoutSinceOmitsQuery() throws Exception {
        enqueueOk("[]");
        List<Schedule> schedules = api.getSchedules("C1");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("/channels/C1/schedules", request.getPath());
        assertTrue(request.getPath().indexOf('?') < 0);
        assertEquals(0, schedules.size());

        assertThrows(IllegalArgumentException.class, () -> api.getSchedules(" "));
    }

    @Test
    void scheduleDetailPathAndFields() throws Exception {
        enqueueOk("{\"id\":\"112233\",\"name\":\"上王者\",\"start_timestamp\":\"1642076400000\","
                + "\"end_timestamp\":\"1642083600000\",\"jump_channel_id\":\"0\",\"remind_type\":\"0\"}");
        Schedule detail = api.getSchedule("123455", "112233");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/channels/123455/schedules/112233", request.getPath());
        assertEquals("112233", detail.getId());
        assertNull(detail.getCreator());

        assertThrows(IllegalArgumentException.class, () -> api.getSchedule("C1", " "));
    }

    @Test
    void createScheduleWrapsBodyInScheduleField() throws Exception {
        enqueueOk("{\"id\":\"S9\",\"name\":\"上王者\",\"start_timestamp\":\"1642076453000\","
                + "\"end_timestamp\":\"1642083653000\",\"jump_channel_id\":\"0\",\"remind_type\":\"0\"}");
        Schedule created = api.createSchedule("C1",
                ScheduleRequest.of("上王者", 1642076453000L, 1642083653000L)
                        .setJumpChannelId("0")
                        .setRemindType(ScheduleRequest.REMIND_NONE));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/channels/C1/schedules", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        // 官方请求体外层包装 schedule 字段，对象不带 id
        JsonNode schedule = body.get("schedule");
        assertEquals("上王者", schedule.get("name").asText());
        assertEquals("1642076453000", schedule.get("start_timestamp").asText());
        assertEquals("1642083653000", schedule.get("end_timestamp").asText());
        assertEquals("0", schedule.get("remind_type").asText());
        assertTrue(schedule.has("jump_channel_id"));
        assertFalse(schedule.has("id"));
        assertEquals("S9", created.getId());
    }

    @Test
    void updateScheduleUsesPatch() throws Exception {
        enqueueOk("{\"id\":\"S1\",\"name\":\"今晚八点上王者\",\"remind_type\":\"1\"}");
        Schedule updated = api.updateSchedule("C1", "S1",
                new ScheduleRequest().setName("今晚八点上王者").setRemindType(ScheduleRequest.REMIND_ON_START));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("PATCH", request.getMethod());
        assertEquals("/channels/C1/schedules/S1", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        assertEquals("今晚八点上王者", body.get("schedule").get("name").asText());
        assertEquals("今晚八点上王者", updated.getName());
    }

    @Test
    void deleteScheduleReturns204NoBody() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204).setBody(""));
        api.deleteSchedule("123456", "112233");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals("/channels/123456/schedules/112233", request.getPath());
    }
}
