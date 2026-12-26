package cn.meilinkj.qqbot.api;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import cn.meilinkj.qqbot.api.request.ScheduleRequest;
import cn.meilinkj.qqbot.api.response.Schedule;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import cn.meilinkj.qqbot.core.util.JsonUtil;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 频道日程接口，对齐官方「服务端接口/内容管理/日程」全部 5 个端点。
 *
 * <p>日程接口频控官方仅在「创建日程」页标注：单管理员 10 次/天、单频道 100 次/天，其余端点官方未标注；
 * 创建/修改/删除要求操作人具有「管理频道」权限，机器人需设置为管理员。</p>
 *
 * <ul>
 *   <li>获取频道日程列表：GET /channels/{channel_id}/schedules?since=
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/get_schedules.html">文档</a></li>
 *   <li>获取日程详情：GET /channels/{channel_id}/schedules/{schedule_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/get_schedule.html">文档</a></li>
 *   <li>创建日程：POST /channels/{channel_id}/schedules
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/post_schedule.html">文档</a></li>
 *   <li>修改日程：PATCH /channels/{channel_id}/schedules/{schedule_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/patch_schedule.html">文档</a></li>
 *   <li>删除日程：DELETE /channels/{channel_id}/schedules/{schedule_id}（成功 204 无响应体）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/schedule/delete_schedule.html">文档</a></li>
 * </ul>
 *
 * <p>官方文档 2026-12-23 起把上述 5 个页面标题全部改为「××【已下线】」（获取日程列表/获取日程详情/创建日程/修改日程/删除日程），
 * 注意框原话：「该接口已下线，以下接口说明仅作历史资料保留，不再适用于当前的接入与调用。」
 * 官方未给出替代接口；日程对象模型页（schedule/model.html）官方未下线，故响应模型 {@link Schedule} 不做废弃标注。</p>
 *
 * @deprecated 官方 2026-12-23 起已下线频道日程全部 5 个接口，接口说明仅作历史资料保留
 */
@Deprecated
public class ScheduleApi {

    private final HttpApiClient http;

    public ScheduleApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：GET /channels/{channel_id}/schedules（获取频道日程列表）。
     * 若带 {@code since}（<b>毫秒</b>时间戳，官方无 start_time 参数）返回结束时间在 since 之后的日程；不带默认返回当天日程。
     * 官方本页未标注分页参数（无 cookie/is_end）。
     *
     * @param since 起始时间戳（毫秒），可为 null 表示不带该 Query
     */
    public List<Schedule> getSchedules(String channelId, Long since) {
        String path = channelPath(channelId) + "/schedules"
                + (since == null ? "" : "?since=" + since);
        JsonNode node = http.executeRaw("GET", path, null);
        return toSchedules(node);
    }

    /** 官方：GET /channels/{channel_id}/schedules（获取当天日程列表），不带 since 的重载。 */
    public List<Schedule> getSchedules(String channelId) {
        return getSchedules(channelId, null);
    }

    /** 官方：GET /channels/{channel_id}/schedules?since=（获取频道日程列表）异步版。 */
    public CompletableFuture<List<Schedule>> getSchedulesAsync(String channelId, Long since) {
        return CompletableFuture.supplyAsync(() -> getSchedules(channelId, since));
    }

    /** 官方：GET /channels/{channel_id}/schedules（获取当天日程列表）异步版。 */
    public CompletableFuture<List<Schedule>> getSchedulesAsync(String channelId) {
        return getSchedulesAsync(channelId, null);
    }

    /** 官方：GET /channels/{channel_id}/schedules/{schedule_id}（获取日程详情）。 */
    public Schedule getSchedule(String channelId, String scheduleId) {
        return http.get(schedulePath(channelId, scheduleId), Schedule.class);
    }

    /** 官方：GET /channels/{channel_id}/schedules/{schedule_id}（获取日程详情）异步版。 */
    public CompletableFuture<Schedule> getScheduleAsync(String channelId, String scheduleId) {
        return http.getAsync(schedulePath(channelId, scheduleId), Schedule.class);
    }

    /**
     * 官方：POST /channels/{channel_id}/schedules（创建日程），请求体外层包装 {@code schedule} 字段（对象不带 id）；
     * 频控：单管理员 10 次/天、单频道 100 次/天；需「管理频道」权限，机器人需设置为管理员。
     */
    public Schedule createSchedule(String channelId, ScheduleRequest schedule) {
        Objects.requireNonNull(schedule, "schedule 不能为空");
        JsonNode node = http.executeRaw("POST", channelPath(channelId) + "/schedules",
                Collections.singletonMap("schedule", schedule));
        return JsonUtil.mapper().convertValue(node, Schedule.class);
    }

    /** 官方：POST /channels/{channel_id}/schedules（创建日程）异步版。 */
    public CompletableFuture<Schedule> createScheduleAsync(String channelId, ScheduleRequest schedule) {
        return CompletableFuture.supplyAsync(() -> createSchedule(channelId, schedule));
    }

    /**
     * 官方：PATCH /channels/{channel_id}/schedules/{schedule_id}（修改日程），请求体同样外层包装 schedule 字段（不带 id）；
     * 需「管理频道」权限，机器人需设置为管理员。
     */
    public Schedule updateSchedule(String channelId, String scheduleId, ScheduleRequest schedule) {
        Objects.requireNonNull(schedule, "schedule 不能为空");
        return http.patch(schedulePath(channelId, scheduleId),
                Collections.singletonMap("schedule", schedule), Schedule.class);
    }

    /** 官方：PATCH /channels/{channel_id}/schedules/{schedule_id}（修改日程）异步版。 */
    public CompletableFuture<Schedule> updateScheduleAsync(String channelId, String scheduleId, ScheduleRequest schedule) {
        Objects.requireNonNull(schedule, "schedule 不能为空");
        return http.patchAsync(schedulePath(channelId, scheduleId),
                Collections.singletonMap("schedule", schedule), Schedule.class);
    }

    /** 官方：DELETE /channels/{channel_id}/schedules/{schedule_id}（删除日程），无响应体，成功返回 HTTP 204；需「管理频道」权限。 */
    public void deleteSchedule(String channelId, String scheduleId) {
        http.delete(schedulePath(channelId, scheduleId));
    }

    /** 官方：DELETE /channels/{channel_id}/schedules/{schedule_id}（删除日程）异步版。 */
    public CompletableFuture<Void> deleteScheduleAsync(String channelId, String scheduleId) {
        return http.deleteAsync(schedulePath(channelId, scheduleId));
    }

    private static String channelPath(String channelId) {
        return "/channels/" + requireNotBlank(channelId, "channelId");
    }

    private static String schedulePath(String channelId, String scheduleId) {
        return channelPath(channelId) + "/schedules/" + requireNotBlank(scheduleId, "scheduleId");
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    /** 官方列表响应为数组根（顶层即 Schedule 数组，无包装对象）。 */
    private static List<Schedule> toSchedules(JsonNode node) {
        if (node == null || node.isNull() || !node.isArray()) {
            return Collections.emptyList();
        }
        return JsonUtil.mapper().convertValue(node, new TypeReference<List<Schedule>>() {
        });
    }
}
