package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.Keyboard;
import cn.meilinkj.qqbot.api.request.MediaUploadRequest;
import cn.meilinkj.qqbot.api.request.MessageMarkdown;
import cn.meilinkj.qqbot.api.request.MessageRequest;
import cn.meilinkj.qqbot.api.request.V2MessageReference;
import cn.meilinkj.qqbot.api.response.MediaUploadResponse;
import cn.meilinkj.qqbot.api.response.SendMessageResponse;
import cn.meilinkj.qqbot.api.support.InlineContent;
import cn.meilinkj.qqbot.api.support.MediaUploader;
import cn.meilinkj.qqbot.api.support.MsgSeqAllocator;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * QQ 群聊 V2 接口。
 *
 * <ul>
 *   <li>发送消息：POST /v2/groups/{group_openid}/messages（100 QPS）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages.post.html">文档</a></li>
 *   <li>撤回消息：DELETE /v2/groups/{group_openid}/messages/{message_id}（2 分钟内，10 QPS）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages_message_id.delete.html">文档</a></li>
 *   <li>富媒体上传：POST /v2/groups/{group_openid}/files（50 QPS）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_files.post.html">文档</a></li>
 * </ul>
 *
 * <p>被动回复：群聊 msg_id 自 2026-11-17 起 <b>60 分钟</b>内有效（原 5 分钟），同一 msg_id 最多回复 5 次，
 * 机器人开发者为该群群主或管理员时放宽到 50 次；主动消息消耗主动额度。</p>
 *
 * <p>该 msg_id 同样可用于单聊接口（{@link C2CApi#replyText}）私聊回复消息发送者，要求双方是好友关系，
 * 有效期与次数按群消息规则计算且<b>与群内回复共用上限</b>。</p>
 */
public class GroupApi {

    private final HttpApiClient http;
    private final MsgSeqAllocator seqAllocator;

    public GroupApi(HttpApiClient http, MsgSeqAllocator seqAllocator) {
        this.http = http;
        this.seqAllocator = seqAllocator;
    }

    private static String base(String groupOpenid) {
        Objects.requireNonNull(groupOpenid, "groupOpenid 不能为空");
        if (groupOpenid.isBlank()) {
            throw new IllegalArgumentException("groupOpenid 不能为空");
        }
        return "/v2/groups/" + groupOpenid;
    }

    /**
     * 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）；100 QPS。
     * 完整请求体，支持文本/Markdown/富媒体/卡片/键盘。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages.post.html">文档</a>
     */
    public SendMessageResponse sendMessage(String groupOpenid, MessageRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.post(base(groupOpenid) + "/messages", request, SendMessageResponse.class);
    }

    public CompletableFuture<SendMessageResponse> sendMessageAsync(String groupOpenid, MessageRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.postAsync(base(groupOpenid) + "/messages", request, SendMessageResponse.class);
    }

    /** 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）主动文本消息。 */
    public SendMessageResponse sendText(String groupOpenid, String content) {
        return sendMessage(groupOpenid, MessageRequest.text(content));
    }

    /**
     * 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）被动回复，自动分配递增 msg_seq
     * （同一 msg_id 最多 5 次，机器人开发者是该群群主或管理员时 50 次；60 分钟内有效）。
     * msgId 来自 GROUP_AT_MESSAGE_CREATE / GROUP_MESSAGE_CREATE 事件的 d.id。
     */
    public SendMessageResponse replyText(String groupOpenid, String msgId, String content) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        return sendMessage(groupOpenid, MessageRequest.text(content).replyTo(msgId, seqAllocator.next(msgId)));
    }

    /**
     * 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）Markdown（msg_type=2）被动回复，
     * 自动分配递增 msg_seq，时效与次数规则同 {@link #replyText}。
     *
     * <p>{@code msg_id} / {@code msg_seq} 是请求体顶层字段，与 {@code msg_type} 无关：官方「Markdown + 键盘」
     * 请求示例本身就带这两个字段，所以 Markdown 同样算被动回复，<b>不消耗主动消息额度</b>。
     * 2026-04-23 起单聊与群聊的自定义 Markdown 能力对所有机器人开放，无需申请 Markdown 模板
     * （频道场景仍需内邀）。</p>
     *
     * <p>传 markdown 后顶层 {@code content} 必须为空，否则平台判参数冲突（{@code 22006} / {@code 304061}）。</p>
     */
    public SendMessageResponse replyMarkdown(String groupOpenid, String msgId, String markdown) {
        return replyMarkdown(groupOpenid, msgId, MessageMarkdown.ofContent(markdown));
    }

    /** 同上，改用完整 {@link MessageMarkdown}（模板参数、{@code force_verify_image_resource} 等）。 */
    public SendMessageResponse replyMarkdown(String groupOpenid, String msgId, MessageMarkdown markdown) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        Objects.requireNonNull(markdown, "markdown 不能为空");
        return sendMessage(groupOpenid, MessageRequest.markdown(markdown).replyTo(msgId, seqAllocator.next(msgId)));
    }

    /**
     * Markdown 被动回复并 @ 指定群成员，等价于把 {@link InlineContent#atUser(String)} 拼在正文最前面。
     *
     * @param memberOpenid 被 @ 成员的 {@code member_openid}（事件 {@code author.member_openid}），
     *                     传 {@code user_openid} 在群聊里 @ 不到人
     */
    public SendMessageResponse replyMarkdownAt(String groupOpenid, String msgId, String markdown, String memberOpenid) {
        return replyMarkdown(groupOpenid, msgId, InlineContent.atUser(memberOpenid) + " " + markdown);
    }

    /**
     * Markdown 被动回复并以引用气泡关联原文（官方 {@code message_reference}，可与 {@code msg_id} 同时携带）。
     *
     * @param refMsgIdx 被引用消息索引：非机器人消息取事件 {@code message_scene.ext} 的 {@code msg_idx}，
     *                  机器人自己发的消息取发消息响应的 {@code ext_info.ref_idx}
     */
    public SendMessageResponse replyMarkdownWithReference(String groupOpenid, String msgId, String markdown, String refMsgIdx) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        Objects.requireNonNull(refMsgIdx, "refMsgIdx 不能为空");
        return sendMessage(groupOpenid, MessageRequest.markdown(MessageMarkdown.ofContent(markdown))
                .replyTo(msgId, seqAllocator.next(msgId))
                .setMessageReference(V2MessageReference.of(refMsgIdx)));
    }

    /** Markdown 被动回复并附带内嵌键盘（按钮回调走 {@code INTERACTION_CREATE} 事件）。 */
    public SendMessageResponse replyMarkdownWithKeyboard(String groupOpenid, String msgId, String markdown, Keyboard keyboard) {
        Objects.requireNonNull(msgId, "msgId 不能为空");
        Objects.requireNonNull(keyboard, "keyboard 不能为空");
        return sendMessage(groupOpenid, MessageRequest.markdown(MessageMarkdown.ofContent(markdown))
                .replyTo(msgId, seqAllocator.next(msgId))
                .setKeyboard(keyboard));
    }

    /** 官方：POST files + POST messages（上传群聊富媒体并发送图片消息，file_type=1）一步完成。 */
    public SendMessageResponse sendImageByUrl(String groupOpenid, String imageUrl) {
        MediaUploadResponse uploaded = uploadMedia(groupOpenid, MediaUploadRequest.ofUrl(1, imageUrl));
        return sendMessage(groupOpenid, MessageRequest.media(uploaded.getFileInfo()));
    }

    /**
     * 官方：DELETE /v2/groups/{group_openid}/messages/{message_id}（撤回群聊消息）；10 QPS，仅支持 2 分钟内；管理员机器人可撤回群成员消息。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages_message_id.delete.html">文档</a>
     *
     * <p>失败以 {@link ApiException} 抛出，官方错误码（2026-11-27 起区分两种「已撤回」场景）：
     * {@code 40061001} 请求参数无效、{@code 40062003} 无操作权限、{@code 40064004} 已超出撤回时限
     * （{@link ApiException#isRecallWindowExceeded()}）、{@code 40064009} 消息已被<b>其他成员</b>撤回
     * （{@link ApiException#isRecalledByOtherMember()}）、{@code 40064010} 消息已被<b>本机器人</b>撤回不可重复操作
     * （{@link ApiException#isAlreadyRecalledByBot()}）、{@code 50065001} 撤回失败可重试。</p>
     */
    public void recall(String groupOpenid, String messageId) {
        Objects.requireNonNull(messageId, "messageId 不能为空");
        http.delete(base(groupOpenid) + "/messages/" + messageId);
    }

    public CompletableFuture<Void> recallAsync(String groupOpenid, String messageId) {
        Objects.requireNonNull(messageId, "messageId 不能为空");
        return http.deleteAsync(base(groupOpenid) + "/messages/" + messageId);
    }

    /**
     * 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）；50 QPS。URL 方式或携带 upload_id 分片合并。
     * <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_files.post.html">文档</a>
     */
    public MediaUploadResponse uploadMedia(String groupOpenid, MediaUploadRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return MediaUploader.upload(http, base(groupOpenid), request);
    }

    /** 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）二进制直传方式（≤5MB）。 */
    public MediaUploadResponse uploadBinary(String groupOpenid, int fileType, String fileName, byte[] data) {
        return MediaUploader.uploadBinary(http, base(groupOpenid), fileType, fileName, data);
    }

    /** 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）分片上传方式（大文件推荐）。 */
    public MediaUploadResponse uploadChunked(String groupOpenid, int fileType, String fileName, byte[] data) {
        return MediaUploader.uploadChunked(http, base(groupOpenid), fileType, fileName, data);
    }

    /** 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）本地文件封装：≤5MB 直传，否则分片。 */
    public MediaUploadResponse uploadFile(String groupOpenid, int fileType, Path file) throws IOException {
        return MediaUploader.uploadAuto(http, base(groupOpenid), fileType,
                file.getFileName().toString(), Files.readAllBytes(file));
    }
}