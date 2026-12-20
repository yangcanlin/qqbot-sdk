package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.GuildAnnouncementRequest;
import cn.meilinkj.qqbot.api.response.GuildAnnouncement;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 频道公告接口，对齐官方「服务端接口/频道管理/内容管理」公告相关的 2 个端点。官方本页未标注频控。
 *
 * <ul>
 *   <li>创建频道公告：POST /guilds/{guild_id}/announces
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/announces/post_guild_announces.html">文档</a></li>
 *   <li>删除频道公告：DELETE /guilds/{guild_id}/announces/{message_id}
 *       <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/announces/delete_guild_announces.html">文档</a></li>
 * </ul>
 *
 * <p>公告类型分为消息类型的频道公告和推荐子频道类型的频道公告，二者不能同时存在，会互相顶替设置；
 * 同频道内推荐子频道最多只能创建 3 条，且只有子频道权限为全体成员可见才可设为推荐子频道。
 * 删除推荐子频道类型的频道公告请把路径中的 {@code message_id} 设为哨兵值 {@code all}（见 {@link #deleteRecommendChannelAnnouncements}）。</p>
 *
 * <p>官方文档 2026-12-18 起把这两个页面标题改为「创建频道公告【已下线】」「删除频道公告【已下线】」，
 * 原话：「该接口已下线，以下接口说明仅作历史资料保留，不再适用于当前的接入与调用。」
 * 子频道级公告（/channels/{channel_id}/announces）官方更早只标了「2022年3月15日后废弃」，SDK 从未封装；
 * 群公告请改用 {@link GroupManageApi#getAnnounces} （GET /v2/groups/{group_openid}/announces，官方 2026-12-11 新增）。</p>
 *
 * @deprecated 官方已下线频道级公告的创建/删除接口，接口说明仅作历史资料保留
 */
@Deprecated
public class AnnouncementApi {

    /** 删除公告时官方支持的路径哨兵值：不校验 message_id，用于删除推荐子频道类型的公告 */
    public static final String MESSAGE_ID_ALL = "all";

    private final HttpApiClient http;

    public AnnouncementApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：POST /guilds/{guild_id}/announces（创建频道公告），创建频道全局公告。官方 2026-12-18 起该接口已下线，说明仅作历史资料。
     *
     * <p>{@code message_id} 有值则优选将某条消息设置为成员公告（此时 channel_id 必填）；
     * 推荐子频道类型公告请将 message_id 置空并设置 announces_type 与 recommend_channels，会一次全部替换推荐子频道列表。</p>
     */
    public GuildAnnouncement createAnnouncement(String guildId, GuildAnnouncementRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.post(announcesPath(guildId), request, GuildAnnouncement.class);
    }

    /** 官方：POST /guilds/{guild_id}/announces（创建频道公告）异步版。 */
    public CompletableFuture<GuildAnnouncement> createAnnouncementAsync(String guildId, GuildAnnouncementRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.postAsync(announcesPath(guildId), request, GuildAnnouncement.class);
    }

    /**
     * 官方：DELETE /guilds/{guild_id}/announces/{message_id}（删除频道公告），删除指定 message_id 的全局公告；成功 204 无响应体。
     * 官方 2026-12-18 起该接口已下线，说明仅作历史资料。
     *
     * <p>message_id 有值时官方会校验其合法性；若不校验 message_id（例如删除推荐子频道类型的公告），请传哨兵值 {@code all}，
     * 可直接使用 {@link #deleteRecommendChannelAnnouncements(String)}。</p>
     */
    public void deleteAnnouncement(String guildId, String messageId) {
        http.delete(announcePath(guildId, messageId));
    }

    /** 官方：DELETE /guilds/{guild_id}/announces/{message_id}（删除频道公告）异步版。 */
    public CompletableFuture<Void> deleteAnnouncementAsync(String guildId, String messageId) {
        return http.deleteAsync(announcePath(guildId, messageId));
    }

    /** 官方：DELETE /guilds/{guild_id}/announces/all —— 删除推荐子频道类型的频道公告（message_id 传 all）。 */
    public void deleteRecommendChannelAnnouncements(String guildId) {
        http.delete(announcePath(guildId, MESSAGE_ID_ALL));
    }

    /** 官方：DELETE /guilds/{guild_id}/announces/all（删除推荐子频道类型的频道公告）异步版。 */
    public CompletableFuture<Void> deleteRecommendChannelAnnouncementsAsync(String guildId) {
        return http.deleteAsync(announcePath(guildId, MESSAGE_ID_ALL));
    }

    private static String announcesPath(String guildId) {
        return "/guilds/" + requireNotBlank(guildId, "guildId") + "/announces";
    }

    private static String announcePath(String guildId, String messageId) {
        return announcesPath(guildId) + "/" + requireNotBlank(messageId, "messageId");
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
