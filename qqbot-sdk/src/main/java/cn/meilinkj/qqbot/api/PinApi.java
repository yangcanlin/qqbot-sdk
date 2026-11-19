package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.response.PinsMessage;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 精华消息接口，对齐官方「服务端接口/频道管理/内容管理/精华消息」全部 3 个端点。官方本页未标注频控。
 *
 * <ul>
 *   <li>添加精华消息：PUT /channels/{channel_id}/pins/{message_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/pins/put_pins_message.html">文档</a></li>
 *   <li>删除精华消息：DELETE /channels/{channel_id}/pins/{message_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/pins/delete_pins_message.html">文档</a></li>
 *   <li>获取精华消息：GET /channels/{channel_id}/pins
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/pins/get_pins_message.html">文档</a></li>
 * </ul>
 *
 * <p>官方约束：精华消息在一个子频道内最多只能创建 {@value #MAX_PINS} 条，且只有可见的消息才能被设置为精华消息；
 * 添加接口返回对象中的 {@code message_ids} 为当前请求后子频道内所有精华消息 id 数组。
 * 获取接口无分页参数，一次返回全部。删除子频道内全部精华消息请将 message_id 设为哨兵值 {@code all}。</p>
 */
public class PinApi {

    /** 官方：单个子频道内精华消息上限 20 条 */
    public static final int MAX_PINS = 20;

    /** 删除全部精华消息时官方支持的路径哨兵值 */
    public static final String MESSAGE_ID_ALL = "all";

    private final HttpApiClient http;

    public PinApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：PUT /channels/{channel_id}/pins/{message_id}（添加精华消息），添加子频道内的精华消息；无请求体。
     *
     * <p>官方约束：单个子频道最多 20 条精华消息，只有可见的消息才能被设置为精华消息。
     * 返回的 {@code message_ids} 为本次请求后子频道内全部精华消息 id。</p>
     */
    public PinsMessage addPin(String channelId, String messageId) {
        return http.put(pinPath(channelId, messageId), null, PinsMessage.class);
    }

    /** 官方：PUT /channels/{channel_id}/pins/{message_id}（添加精华消息）异步版。 */
    public CompletableFuture<PinsMessage> addPinAsync(String channelId, String messageId) {
        return http.putAsync(pinPath(channelId, messageId), null, PinsMessage.class);
    }

    /**
     * 官方：DELETE /channels/{channel_id}/pins/{message_id}（删除精华消息），删除指定 message_id 的精华消息；成功 204 无响应体。
     * 删除子频道内全部精华消息请传哨兵值 {@code all}，或用 {@link #removeAllPins(String)}。
     */
    public void removePin(String channelId, String messageId) {
        http.delete(pinPath(channelId, messageId));
    }

    /** 官方：DELETE /channels/{channel_id}/pins/{message_id}（删除精华消息）异步版。 */
    public CompletableFuture<Void> removePinAsync(String channelId, String messageId) {
        return http.deleteAsync(pinPath(channelId, messageId));
    }

    /** 官方：DELETE /channels/{channel_id}/pins/all —— 删除子频道内全部精华消息（message_id 传 all）。 */
    public void removeAllPins(String channelId) {
        http.delete(pinPath(channelId, MESSAGE_ID_ALL));
    }

    /** 官方：DELETE /channels/{channel_id}/pins/all（删除子频道内全部精华消息）异步版。 */
    public CompletableFuture<Void> removeAllPinsAsync(String channelId) {
        return http.deleteAsync(pinPath(channelId, MESSAGE_ID_ALL));
    }

    /** 官方：GET /channels/{channel_id}/pins（获取精华消息），无分页参数，一次返回子频道内全部精华消息（最多 20 条）。 */
    public PinsMessage getPins(String channelId) {
        return http.get(pinsPath(channelId), PinsMessage.class);
    }

    /** 官方：GET /channels/{channel_id}/pins（获取精华消息）异步版。 */
    public CompletableFuture<PinsMessage> getPinsAsync(String channelId) {
        return http.getAsync(pinsPath(channelId), PinsMessage.class);
    }

    private static String pinsPath(String channelId) {
        return "/channels/" + requireNotBlank(channelId, "channelId") + "/pins";
    }

    private static String pinPath(String channelId, String messageId) {
        return pinsPath(channelId) + "/" + requireNotBlank(messageId, "messageId");
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
