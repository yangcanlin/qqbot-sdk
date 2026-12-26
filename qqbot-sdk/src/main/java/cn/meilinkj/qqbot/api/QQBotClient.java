package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.support.MsgSeqAllocator;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.event.QQBotEventBus;
import cn.meilinkj.qqbot.core.gateway.GatewayClient;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import okhttp3.OkHttpClient;

import java.time.Duration;
import java.util.Objects;

/**
 * SDK 接口调用入口：组装鉴权、HTTP、网关、事件总线与各业务 API。
 *
 * <p>2.0 起事件订阅统一走 {@link #bus()}（或用 {@code cn.meilinkj.qqbot.runtime.QQBot}
 * 一台实例一个入口）：</p>
 *
 * <pre>{@code
 * QQBotConfig config = QQBotConfig.builder(appId, appSecret)
 *         .intents(Intents.of(Intents.GROUP_AND_C2C_EVENT))
 *         .build();
 * try (QQBotClient client = new QQBotClient(config)) {
 *     client.bus().on(GroupAtMessageCreateEvent.class)
 *             .register(e -> client.group().replyText(e.getGroupOpenid(), e.getId(), e.getContent()));
 *     client.start();
 * }
 * }</pre>
 *
 * <p>协议与接口定义见官方文档 <a href="https://bot.q.qq.com/wiki/develop/api-v2/">QQ 机器人开发文档</a>。</p>
 */
public class QQBotClient implements AutoCloseable {

    private final QQBotConfig config;
    private final OkHttpClient httpClient;
    private final AccessTokenManager tokenManager;
    private final HttpApiClient http;
    private final QQBotEventBus bus;
    private final GatewayClient gateway;
    private final BotApi botApi;
    private final GroupApi groupApi;
    private final GroupManageApi groupManageApi;
    private final C2CApi c2cApi;
    private final ChannelApi channelApi;
    private final ChannelManageApi channelManageApi;
    private final InteractionApi interactionApi;
    private final MenuApi menuApi;
    private final PanelApi panelApi;
    private final GatewayInfoApi gatewayInfoApi;
    private final GuildMemberApi guildMemberApi;
    private final GuildRoleApi guildRoleApi;
    private final ChannelPermissionApi channelPermissionApi;
    private final GuildSpeakApi guildSpeakApi;
    private final AnnouncementApi announcementApi;
    private final PinApi pinApi;
    private final ReactionApi reactionApi;
    private final ScheduleApi scheduleApi;
    private final ChannelAudioApi channelAudioApi;
    private final ThreadApi threadApi;
    private final ApiPermissionApi apiPermissionApi;
    private final MaterialApi materialApi;

    public QQBotClient(QQBotConfig config) {
        this(config, config.getAppId());
    }

    /**
     * @param busName 事件总线名称，只影响线程名与诊断输出；多台实例在同一进程内建议传机器人名字
     */
    public QQBotClient(QQBotConfig config, String busName) {
        this.config = Objects.requireNonNull(config, "config 不能为空");
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(Duration.ofMillis(config.getConnectTimeoutMs()))
                .readTimeout(Duration.ofMillis(config.getReadTimeoutMs()))
                .writeTimeout(Duration.ofMillis(config.getWriteTimeoutMs()))
                .build();
        this.tokenManager = new AccessTokenManager(config, httpClient);
        this.http = new HttpApiClient(config, tokenManager, httpClient);
        this.bus = new QQBotEventBus(config, busName);
        this.gateway = new GatewayClient(config, tokenManager, http, bus);
        MsgSeqAllocator seqAllocator = new MsgSeqAllocator();
        this.botApi = new BotApi(http);
        this.groupApi = new GroupApi(http, seqAllocator);
        this.groupManageApi = new GroupManageApi(http);
        this.c2cApi = new C2CApi(http, seqAllocator);
        this.channelApi = new ChannelApi(http);
        this.channelManageApi = new ChannelManageApi(http);
        this.interactionApi = new InteractionApi(http);
        this.menuApi = new MenuApi(http);
        this.panelApi = new PanelApi(http);
        this.gatewayInfoApi = new GatewayInfoApi(http);
        this.guildMemberApi = new GuildMemberApi(http);
        this.guildRoleApi = new GuildRoleApi(http);
        this.channelPermissionApi = new ChannelPermissionApi(http);
        this.guildSpeakApi = new GuildSpeakApi(http);
        this.announcementApi = new AnnouncementApi(http);
        this.pinApi = new PinApi(http);
        this.reactionApi = new ReactionApi(http);
        this.scheduleApi = new ScheduleApi(http);
        this.channelAudioApi = new ChannelAudioApi(http);
        this.threadApi = new ThreadApi(http);
        this.apiPermissionApi = new ApiPermissionApi(http);
        this.materialApi = new MaterialApi(http);
    }

    /** 启动 WebSocket 网关（自动鉴权、心跳、断线重连、会话恢复）。 */
    public void start() {
        gateway.start();
    }

    /** 注册网关生命周期回调（2.0+）：连接成功、重连计划、不可恢复错误停连、关闭。 */
    public QQBotClient onGatewayLifecycle(GatewayLifecycleListener listener) {
        gateway.addLifecycleListener(listener);
        return this;
    }

    /** 注销网关生命周期回调。 */
    public void removeGatewayLifecycle(GatewayLifecycleListener listener) {
        gateway.removeLifecycleListener(listener);
    }

    /** 官方：机器人章节接口 GET /users/@me、GET /users/@me/guilds、GET /v2/groups/{group_openid}/bot_state、POST /v2/generate_url_link（详情/频道列表/群内状态/分享链接）。 */
    public BotApi bot() {
        return botApi;
    }

    /** 官方：消息收发/群聊接口 POST /v2/groups/{group_openid}/messages、DELETE .../messages/{message_id}、POST .../files（发消息/撤回/富媒体上传）。 */
    public GroupApi group() {
        return groupApi;
    }

    /** 官方：群聊管理章节 17 个接口（群信息/群公告列表/群成员/批量移除/黑名单/禁言/入群申请与审批/自动审批策略）。 */
    public GroupManageApi groupManage() {
        return groupManageApi;
    }

    /** 官方：消息收发/单聊接口 POST /v2/users/{user_openid}/messages、.../stream_messages、DELETE .../messages/{message_id}、POST .../files、GET .../info（发消息/流式/撤回/富媒体/用户信息，含输入中与唤醒消息）。 */
    public C2CApi c2c() {
        return c2cApi;
    }

    /** 官方：消息收发/频道接口 POST /channels/{channel_id}/messages、DELETE .../messages/{message_id}、POST /users/@me/dms、POST /dms/{guild_id}/messages（子频道与私信）。 */
    public ChannelApi channel() {
        return channelApi;
    }

    /** 官方：PUT /interactions/{interaction_id}（互动事件响应，按钮点击回执）。 */
    public InteractionApi interaction() {
        return interactionApi;
    }

    /** 官方：频道管理章节 6 个接口 GET /guilds/{guild_id}、GET /guilds/{guild_id}/channels、POST .../channels、GET/PUT/PATCH/DELETE /channels/{channel_id}（频道与子频道增删改查）。 */
    public ChannelManageApi channelManage() {
        return channelManageApi;
    }

    /** 官方：GET /v2/menu、PUT /v2/menu（查询与修改全局自定义菜单，仅单聊场景生效）。 */
    public MenuApi menu() {
        return menuApi;
    }

    /** 官方：/v2/panels 系列 6 个接口（指令面板列表/创建/详情/修改/删除/关联对象）。 */
    public PanelApi panel() {
        return panelApi;
    }

    /** 官方：GET /gateway（获取通用 WSS 接入点）。SDK 内部建连已自动调用，业务侧一般无需使用。 */
    public GatewayInfoApi gatewayInfo() {
        return gatewayInfoApi;
    }

    /** 官方：频道管理/频道成员 5 个接口（在线成员数/成员列表 after 游标/身份组成员 start_index 翻页/成员详情/删除成员），多数需私域机器人开通。 */
    public GuildMemberApi guildMember() {
        return guildMemberApi;
    }

    /** 官方：频道管理/身份组管理 6 个接口（身份组列表/创建/修改/删除/成员加组/成员退组），role_id=5 加退组需带子频道。 */
    public GuildRoleApi guildRole() {
        return guildRoleApi;
    }

    /** 官方：频道管理/子频道权限 4 个接口（用户权限与身份组权限的查询/修改，add/remove 双位掩码，修改成功返回 204）。 */
    public ChannelPermissionApi channelPermission() {
        return channelPermissionApi;
    }

    /** 官方：频道管理/发言管理 4 个接口（消息频率设置查询、全员/指定成员/批量成员禁言，mute_seconds 为秒字符串）。 */
    public GuildSpeakApi guildSpeak() {
        return guildSpeakApi;
    }

    /**
     * 官方：频道管理/公告 2 个接口（创建频道公告、删除公告，message_id 支持 all 哨兵清空）。
     * 官方 2026-12-18 起把这两个接口标注为【已下线】，说明仅作历史资料保留。
     *
     * @deprecated 官方已下线频道级公告接口；群公告用 {@link #groupManage()} 的
     *             {@link GroupManageApi#getAnnounces(String, String, Integer)}
     */
    @Deprecated
    public AnnouncementApi announcement() {
        return announcementApi;
    }

    /** 官方：频道管理/精华消息 3 个接口（添加/删除/获取精华，单频道上限 20 条）。 */
    public PinApi pin() {
        return pinApi;
    }

    /** 官方：消息收发/表情表态 3 个接口（发表/删除表态成功 204，获取表态用户列表用 cookie 翻页），仅频道场景。 */
    public ReactionApi reaction() {
        return reactionApi;
    }

    /**
     * 官方：频道管理/日程 5 个接口（日程列表/详情/创建/修改/删除，since 为毫秒时间戳）。
     * 官方 2026-12-23 起把这 5 个接口页面全部标注为【已下线】，说明仅作历史资料保留，官方未给出替代接口。
     *
     * @deprecated 官方已下线频道日程全部 5 个接口，这些调用不要再进新功能
     */
    @Deprecated
    public ScheduleApi schedule() {
        return scheduleApi;
    }

    /** 官方：频道管理/音频 3 个接口（音频控制 status 0~3、机器人上麦/下麦）。 */
    public ChannelAudioApi channelAudio() {
        return channelAudioApi;
    }

    /** 官方：频道管理/论坛帖子 4 个接口（帖子列表 is_finish 翻页/详情/发表返回异步 task_id/删除 204）。 */
    public ThreadApi thread() {
        return threadApi;
    }

    /** 官方：频道管理/接口授权管理 2 个接口（获取频道可用权限列表、发送授权链接，默认每频道每天 3 条，最终需频道管理员确认）。 */
    public ApiPermissionApi apiPermission() {
        return apiPermissionApi;
    }

    /** 官方：消息收发/素材管理 4 个接口（prepare/直传 presigned_url 取 ETag/complete 换 qqbot-media:// 引用，查询与删除释放 100 张配额）。 */
    public MaterialApi material() {
        return materialApi;
    }

    public GatewayClient gateway() {
        return gateway;
    }

    /** 事件总线（2.0+）：订阅、拦截、去重与登记诊断都在此处。 */
    public QQBotEventBus bus() {
        return bus;
    }

    public QQBotConfig getConfig() {
        return config;
    }

    /** 断开网关，保留事件总线、订阅登记与 HTTP 资源，可再次 {@link #start()}。 */
    public void stop() {
        gateway.disconnect();
    }

    /** 关闭网关、事件通道与 HTTP 资源。 */
    public void shutdown() {
        gateway.shutdown();
        bus.shutdown();
        http.shutdown();
        httpClient.dispatcher().executorService().shutdown();
        httpClient.connectionPool().evictAll();
    }

    @Override
    public void close() {
        shutdown();
    }
}