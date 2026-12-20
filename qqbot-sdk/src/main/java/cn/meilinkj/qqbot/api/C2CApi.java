package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.InputNotify;
import cn.meilinkj.qqbot.api.request.Keyboard;
import cn.meilinkj.qqbot.api.request.MediaUploadRequest;
import cn.meilinkj.qqbot.api.request.MessageMarkdown;
import cn.meilinkj.qqbot.api.request.MessageRequest;
import cn.meilinkj.qqbot.api.request.StreamMessageRequest;
import cn.meilinkj.qqbot.api.request.V2MessageReference;
import cn.meilinkj.qqbot.api.response.MediaUploadResponse;
import cn.meilinkj.qqbot.api.response.SendMessageResponse;
import cn.meilinkj.qqbot.api.response.StreamMessageResponse;
import cn.meilinkj.qqbot.api.response.UserInfo;
import cn.meilinkj.qqbot.api.support.MediaUploader;
import cn.meilinkj.qqbot.api.support.MsgSeqAllocator;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * QQ 单聊（C2C）V2 接口。
 *
 * <ul>
 *   <li>发送消息：POST /v2/users/{user_openid}/messages
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_messages.post.html">文档</a></li>
 *   <li>撤回消息：DELETE /v2/users/{user_openid}/messages/{message_id}（2 分钟内）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_messages_message_id.delete.html">文档</a></li>
 *   <li>富媒体上传：POST /v2/users/{user_openid}/files
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_files.post.html">文档</a></li>
 *   <li>流式消息：POST /v2/users/{user_openid}/stream_messages
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_stream_messages.post.html">文档</a></li>
 *   <li>用户信息：GET /v2/users/{user_openid}/info
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_info.get.html">文档</a></li>
 * </ul>
 *
 * <p>被动回复：单聊 msg_id 60 分钟内有效，最多回复 4 次。
 * 单聊独有能力：输入中状态（msg_type=6）、互动召回（is_wakeup，与 msg_id/event_id 互斥）。</p>
 *
 * <p><b>群消息的 msg_id 也能用于本接口做单聊被动回复</b>（2026-11-17 起）：私聊回复该群消息的发送者，
 * 要求双方是好友关系；有效期与次数按群消息规则计算（60 分钟、同一 msg_id 5 次，机器人开发者是该群
 * 群主或管理员时放宽到 50 次），且<b>与群内回复共用次数上限</b>。</p>
 */
public class C2CApi {

    private final HttpApiClient http;
    private final MsgSeqAllocator seqAllocator;

    public C2CApi(HttpApiClient http, MsgSeqAllocator seqAllocator) {
        this.http = http;
        this.seqAllocator = seqAllocator;
    }

    private static String base(String userOpenid) {
        Objects.requireNonNull(userOpenid, "userOpenid 不能为空");
        if (userOpenid.isBlank()) {
            throw new IllegalArgumentException("userOpenid 不能为空");
        }
        return "/v2/users/" + userOpenid;
    }

    /**
     * 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）；100 QPS。完整请求体。
     * 文本与 Markdown 消息可携带自动建议 {@code suggest_prompt}（最多 3 条、每条最多 20 个汉字），
     * 见 {@link cn.meilinkj.qqbot.api.request.SuggestPrompt}。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_messages.post.html">文档</a>
     */
    public SendMessageResponse sendMessage(String userOpenid, MessageRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.post(base(userOpenid) + "/messages", request, SendMessageResponse.class);
    }

    public CompletableFuture<SendMessageResponse> sendMessageAsync(String userOpenid, MessageRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.postAsync(base(userOpenid) + "/messages", request, SendMessageResponse.class);
    }

    /** 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）主动文本消息。 */
    public SendMessageResponse sendText(String userOpenid, String content) {
        return sendMessage(userOpenid, MessageRequest.text(content));
    }

    /**
     * 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）被动回复，自动分配递增 msg_seq（同一 msg_id 最多 4 次）。
     * msgId 来自 C2C_MESSAGE_CREATE 事件的 d.id；传入群消息的 d.id 即为「私聊回复群消息发送者」
     * （2026-11-17 起支持，要求好友关系，次数与群内回复共用上限）。
     */
    public SendMessageResponse replyText(String userOpenid, String msgId, String content) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        return sendMessage(userOpenid, MessageRequest.text(content).replyTo(msgId, seqAllocator.next(msgId)));
    }

    /**
     * 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）Markdown（msg_type=2）被动回复，
     * 自动分配递增 msg_seq（同一 msg_id 最多 4 次，60 分钟内有效）。时效与次数规则同 {@link #replyText}。
     *
     * <p>{@code msg_id} / {@code msg_seq} 与 {@code msg_type} 无关，官方「Markdown 消息（msg_type=2）」
     * 请求示例本身就带这两个字段，所以 Markdown 属于被动回复，<b>不消耗主动消息额度</b>；
     * 2026-04-23 起单聊自定义 Markdown 能力对所有机器人开放，无需申请模板。</p>
     *
     * <p>需要打字机效果请改用 {@link #sendStream}：单聊流式只在 {@code /stream_messages} 端点支持，
     * 群聊不支持流式参数。</p>
     */
    public SendMessageResponse replyMarkdown(String userOpenid, String msgId, String markdown) {
        return replyMarkdown(userOpenid, msgId, MessageMarkdown.ofContent(markdown));
    }

    /** 同上，改用完整 {@link MessageMarkdown}（模板参数、{@code force_verify_image_resource} 等）。 */
    public SendMessageResponse replyMarkdown(String userOpenid, String msgId, MessageMarkdown markdown) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        Objects.requireNonNull(markdown, "markdown 不能为空");
        return sendMessage(userOpenid, MessageRequest.markdown(markdown).replyTo(msgId, seqAllocator.next(msgId)));
    }

    /**
     * Markdown 被动回复并以引用气泡关联原文（官方 {@code message_reference}，可与 {@code msg_id} 同时携带）。
     *
     * @param refMsgIdx 非机器人消息取事件 {@code message_scene.ext} 的 {@code msg_idx}，
     *                  机器人自己发的消息取发消息响应的 {@code ext_info.ref_idx}
     */
    public SendMessageResponse replyMarkdownWithReference(String userOpenid, String msgId, String markdown, String refMsgIdx) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        Objects.requireNonNull(refMsgIdx, "refMsgIdx 不能为空");
        return sendMessage(userOpenid, MessageRequest.markdown(MessageMarkdown.ofContent(markdown))
                .replyTo(msgId, seqAllocator.next(msgId))
                .setMessageReference(V2MessageReference.of(refMsgIdx)));
    }

    /** Markdown 被动回复并附带内嵌键盘（按钮回调走 {@code INTERACTION_CREATE} 事件）。 */
    public SendMessageResponse replyMarkdownWithKeyboard(String userOpenid, String msgId, String markdown, Keyboard keyboard) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        Objects.requireNonNull(keyboard, "keyboard 不能为空");
        return sendMessage(userOpenid, MessageRequest.markdown(MessageMarkdown.ofContent(markdown))
                .replyTo(msgId, seqAllocator.next(msgId))
                .setKeyboard(keyboard));
    }

    /** 官方：POST /v2/users/{user_openid}/messages（发送单聊消息 input_notify 能力，msg_type=6），展示 seconds 秒（1~60）。 */
    public void sendInputNotify(String userOpenid, int seconds) {
        sendMessage(userOpenid, new MessageRequest().setMsgType(6).setInputNotify(InputNotify.typing(seconds)));
    }

    /** 官方：POST /v2/users/{user_openid}/messages（发送单聊消息 is_wakeup=true 互动召回），与被动回复参数互斥。 */
    public SendMessageResponse sendWakeupText(String userOpenid, String content) {
        return sendMessage(userOpenid, MessageRequest.text(content).setIsWakeup(true));
    }

    /**
     * 官方：POST /v2/users/{user_openid}/stream_messages（流式发送单聊消息）；50 QPS。
     * 首片不传 stream_msg_id，响应里的 id 即 stream_msg_id，后续分片携带它并把 index 递增；结束时把 input_state 置 10。
     * 2026-12-18 起可携带自动建议 {@code suggest_prompt}（最多 3 条、每条最多 20 个汉字），官方要求只在
     * input_state=20（消息发送完成）的分片上带，且带建议时正文发完后不能再发 input_state=10，
     * 见 {@link cn.meilinkj.qqbot.api.request.StreamMessageRequest#finishWithSuggest(String...)}。
     * 常见错误码：40007（replace 模式下改动了已下发前缀）、50002（频率限制）。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_stream_messages.post.html">文档</a>
     */
    public StreamMessageResponse sendStream(String userOpenid, StreamMessageRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.post(base(userOpenid) + "/stream_messages", request, StreamMessageResponse.class);
    }

    public CompletableFuture<StreamMessageResponse> sendStreamAsync(String userOpenid, StreamMessageRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.postAsync(base(userOpenid) + "/stream_messages", request, StreamMessageResponse.class);
    }

    /**
     * 官方：GET /v2/users/{user_openid}/info（获取用户基本信息）；10 QPS。
     * 用户与机器人无好友关系时返回 err_code=40184001。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_info.get.html">文档</a>
     */
    public UserInfo getUserInfo(String userOpenid) {
        return http.get(base(userOpenid) + "/info", UserInfo.class);
    }

    public CompletableFuture<UserInfo> getUserInfoAsync(String userOpenid) {
        return http.getAsync(base(userOpenid) + "/info", UserInfo.class);
    }

    /** 官方：POST files + POST messages（上传单聊富媒体并发送图片消息，file_type=1）一步完成。 */
    public SendMessageResponse sendImageByUrl(String userOpenid, String imageUrl) {
        MediaUploadResponse uploaded = uploadMedia(userOpenid, MediaUploadRequest.ofUrl(1, imageUrl));
        return sendMessage(userOpenid, MessageRequest.media(uploaded.getFileInfo()));
    }

    /**
     * 官方：DELETE /v2/users/{user_openid}/messages/{message_id}（撤回单聊消息）；仅支持 2 分钟内。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_messages_message_id.delete.html">文档</a>
     */
    public void recall(String userOpenid, String messageId) {
        Objects.requireNonNull(messageId, "messageId 不能为空");
        http.delete(base(userOpenid) + "/messages/" + messageId);
    }

    public CompletableFuture<Void> recallAsync(String userOpenid, String messageId) {
        Objects.requireNonNull(messageId, "messageId 不能为空");
        return http.deleteAsync(base(userOpenid) + "/messages/" + messageId);
    }

    /**
     * 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）；50 QPS，文件仅能发送到单聊。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_files.post.html">文档</a>
     */
    public MediaUploadResponse uploadMedia(String userOpenid, MediaUploadRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return MediaUploader.upload(http, base(userOpenid), request);
    }

    /** 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）二进制直传方式（≤5MB）。 */
    public MediaUploadResponse uploadBinary(String userOpenid, int fileType, String fileName, byte[] data) {
        return MediaUploader.uploadBinary(http, base(userOpenid), fileType, fileName, data);
    }

    /** 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）分片上传方式（大文件推荐）。 */
    public MediaUploadResponse uploadChunked(String userOpenid, int fileType, String fileName, byte[] data) {
        return MediaUploader.uploadChunked(http, base(userOpenid), fileType, fileName, data);
    }

    /** 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）本地文件封装：≤5MB 直传，否则分片。 */
    public MediaUploadResponse uploadFile(String userOpenid, int fileType, Path file) throws IOException {
        return MediaUploader.uploadAuto(http, base(userOpenid), fileType,
                file.getFileName().toString(), Files.readAllBytes(file));
    }
}