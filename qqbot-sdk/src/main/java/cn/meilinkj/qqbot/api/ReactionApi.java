package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.response.ReactionUsersResult;
import cn.meilinkj.qqbot.api.support.Paging;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 消息表情表态接口，对齐官方「服务端接口/消息收发/表情表态」同页的 3 个端点。官方本页未标注频控。
 *
 * <p>官方限制：目前表情表态仅支持在频道内使用。</p>
 *
 * <ul>
 *   <li>机器人发表表情表态：PUT /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（成功 204 无响应体）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/trans/emoji.html">文档</a></li>
 *   <li>删除机器人发表的表情表态：DELETE /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（成功 204 无响应体，只能删除自己的表态）
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/trans/emoji.html">文档</a></li>
 *   <li>获取消息表情表态的用户列表：GET /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}?cookie=&amp;limit=
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/trans/emoji.html">文档</a></li>
 * </ul>
 *
 * <p>{@code type} 为 int 表情类型，参考官方
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/openapi/emoji/model.html#EmojiType">EmojiType</a>；
 * {@code id} 为 string 表情 ID，参考官方 <a href="https://bot.q.qq.com/wiki/develop/api-v2/openapi/emoji/model.html">Emoji 列表</a>。</p>
 */
public class ReactionApi {

    /** 官方：limit 默认 20 */
    public static final int DEFAULT_LIMIT = 20;
    /** 官方：limit 最多 50，且只在第一次请求时设置 */
    public static final int MAX_LIMIT = 50;

    private final HttpApiClient http;

    public ReactionApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：PUT /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（机器人发表表情表态），
     * 对消息进行表情表态；参数全部在路径中，无请求体，成功返回 HTTP 204（无响应体）。仅限频道场景。
     *
     * @param type    表情类型 int，参考官方 EmojiType
     * @param emojiId 表情 ID（官方字段名 id），参考官方 Emoji 列表
     */
    public void addReaction(String channelId, String messageId, int type, String emojiId) {
        http.put(reactionPath(channelId, messageId, type, emojiId), null);
    }

    /** 官方：PUT /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（发表表情表态）异步版。 */
    public CompletableFuture<Void> addReactionAsync(String channelId, String messageId, int type, String emojiId) {
        return http.putAsync(reactionPath(channelId, messageId, type, emojiId), null);
    }

    /**
     * 官方：DELETE /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（删除机器人发表的表情表态），
     * 删除自己对消息的表情表态；成功返回 HTTP 204（无响应体）。注意只能删除「自己」发表的表态。
     */
    public void removeReaction(String channelId, String messageId, int type, String emojiId) {
        http.delete(reactionPath(channelId, messageId, type, emojiId));
    }

    /** 官方：DELETE /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（删除自己的表情表态）异步版。 */
    public CompletableFuture<Void> removeReactionAsync(String channelId, String messageId, int type, String emojiId) {
        return http.deleteAsync(reactionPath(channelId, messageId, type, emojiId));
    }

    /**
     * 官方：GET /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（获取消息表情表态的用户列表），
     * 拉取对消息指定表情表态的用户列表。
     *
     * <p>官方使用 cookie 分页（非 cursor/offset）：{@code cookie} 为上次请求返回的值，第一次请求无需填写；
     * {@code limit} 每次拉取数量，默认 20、最多 50，且只在第一次请求时设置。
     * 返回的 {@code users/cookie/is_end} 三元组供上层继续翻页（{@code is_end=true} 代表已到最后一页）。</p>
     */
    public ReactionUsersResult getReactionUsers(String channelId, String messageId, int type, String emojiId,
                                                String cookie, Integer limit) {
        return http.get(reactionQueryPath(channelId, messageId, type, emojiId, cookie, limit), ReactionUsersResult.class);
    }

    /** 官方：GET /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（获取表态用户列表）异步版。 */
    public CompletableFuture<ReactionUsersResult> getReactionUsersAsync(String channelId, String messageId, int type,
                                                                        String emojiId, String cookie, Integer limit) {
        return http.getAsync(reactionQueryPath(channelId, messageId, type, emojiId, cookie, limit), ReactionUsersResult.class);
    }

    private static String reactionQueryPath(String channelId, String messageId, int type, String emojiId,
                                            String cookie, Integer limit) {
        if (limit != null && (limit < 1 || limit > MAX_LIMIT)) {
            throw new IllegalArgumentException("limit 取值范围为 1~" + MAX_LIMIT);
        }
        StringBuilder query = Paging.query();
        Paging.add(query, "cookie", cookie);
        Paging.add(query, "limit", limit == null ? null : String.valueOf(limit));
        return reactionPath(channelId, messageId, type, emojiId) + query;
    }

    private static String reactionPath(String channelId, String messageId, int type, String emojiId) {
        return "/channels/" + requireNotBlank(channelId, "channelId")
                + "/messages/" + requireNotBlank(messageId, "messageId")
                + "/reactions/" + type + "/" + requireNotBlank(emojiId, "emojiId");
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
