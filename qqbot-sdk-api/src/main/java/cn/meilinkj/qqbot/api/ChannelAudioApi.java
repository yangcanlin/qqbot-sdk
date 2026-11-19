package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.AudioControl;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 子频道音频控制与麦位接口，对齐官方「服务端接口/内容管理/音频」全部 3 个端点。
 *
 * <p>权限（官方原文）：音频接口仅限<b>音频类机器人</b>才能使用，后续会根据机器人类型自动开通接口权限，
 * 现如需调用，需联系平台申请权限。频控官方未标注。三个端点成功均返回空对象 {@code {}}（不是 204）。</p>
 *
 * <ul>
 *   <li>音频控制：POST /channels/{channel_id}/audio（请求体参照 AudioControl 对象，status 0-3，官方无 control_type）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/audio/audio_control.html">文档</a></li>
 *   <li>机器人上麦：PUT /channels/{channel_id}/mic（官方示例请求体为空对象 {}）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/audio/put_mic.html">文档</a></li>
 *   <li>机器人下麦：DELETE /channels/{channel_id}/mic（官方示例请求体为空对象 {}）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/audio/delete_mic.html">文档</a></li>
 * </ul>
 */
public class ChannelAudioApi {

    private final HttpApiClient http;

    public ChannelAudioApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：POST /channels/{channel_id}/audio（音频控制），请求体为 AudioControl 对象
     * （audio_url/text 仅 status=0 开始播放时传）；成功返回空对象 {}。
     */
    public void audioControl(String channelId, AudioControl control) {
        Objects.requireNonNull(control, "control 不能为空");
        http.post(audioPath(channelId), control, Void.class);
    }

    /** 官方：POST /channels/{channel_id}/audio（音频控制）异步版。 */
    public CompletableFuture<Void> audioControlAsync(String channelId, AudioControl control) {
        Objects.requireNonNull(control, "control 不能为空");
        return http.postAsync(audioPath(channelId), control, Void.class);
    }

    /**
     * 官方：PUT /channels/{channel_id}/mic（机器人上麦），官方示例请求体为空对象 {}；成功返回空对象 {}。
     * 仅 url 参数 channel_id，无其他参数。
     */
    public void putMic(String channelId) {
        http.put(micPath(channelId), Collections.emptyMap(), Void.class);
    }

    /** 官方：PUT /channels/{channel_id}/mic（机器人上麦）异步版。 */
    public CompletableFuture<Void> putMicAsync(String channelId) {
        return http.putAsync(micPath(channelId), Collections.emptyMap(), Void.class);
    }

    /**
     * 官方：DELETE /channels/{channel_id}/mic（机器人下麦），官方示例请求体与响应体均为空对象 {}。
     * 注意与「删除日程/帖子」不同：本端点官方响应为空对象而非 HTTP 204，故显式携带 {} 请求体调用。
     */
    public void deleteMic(String channelId) {
        http.executeRaw("DELETE", micPath(channelId), Collections.emptyMap());
    }

    /** 官方：DELETE /channels/{channel_id}/mic（机器人下麦）异步版。 */
    public CompletableFuture<Void> deleteMicAsync(String channelId) {
        return CompletableFuture.runAsync(() -> deleteMic(channelId));
    }

    private static String audioPath(String channelId) {
        return "/channels/" + requireNotBlank(channelId, "channelId") + "/audio";
    }

    private static String micPath(String channelId) {
        return "/channels/" + requireNotBlank(channelId, "channelId") + "/mic";
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
