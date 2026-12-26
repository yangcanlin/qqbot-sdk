# qqbot-sdk 2.0.3 任务模板 R1~R25

每个模板都可独立抄用。签名、路径、频控与限制条件都来自 SDK 源码与官方 api-v2 文档，
需要更完整的清单见 [api-reference.md](api-reference.md)。

模板里用【事件】/【接口】标出每一行的归属：

- 【事件】= 平台通过网关推给你的事件，走 `client.bus().on(事件类)` 或 `client.bus().onRaw("事件名")`，按「事件名 + intents」订阅；
- 【接口】= 你主动发起的 HTTP 调用，走 `client.group()` / `c2c()` / `channel()` / `groupManage()` / `channelManage()` / `menu()` / `panel()` / `interaction()` / `material()` 等，有频控与权限前提。

**可运行的完整示例**在仓库的 `qqbot-sdk-example` 模块，按用途分组：
`gettingstarted/HelloGroupBot`、`event/EventListenerSamples`、`gateway/GatewayStatusWatch`、
`message/GroupMessageSamples`、`message/RichMediaSamples`、`message/C2CStreamSample`、
`manage/GroupManageSamples`、`manage/ChannelManageSamples`、`manage/MenuAndPanelSamples`、
`multi/MultiBotDemo`、`plugin/EchoPlugin`、`plugin/BlacklistPlugin`、
`springboot/SpringBootEchoApplication` 及其 `listener/`、`config/`、`lifecycle/` 三个子包。

## R0 通用骨架（编程式，一台机器人）

```java
import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.gateway.Intents;

QQBotConfig config = QQBotConfig.builder(
                System.getenv("QQBOT_APP_ID"), System.getenv("QQBOT_APP_SECRET"))
        .intents(Intents.of(Intents.GROUP_AND_C2C_EVENT, Intents.INTERACTION, Intents.MESSAGE_AUDIT))
        .build();                                       // 其余参数都有默认值，见 api-reference.md 第七节

try (QQBotClient client = new QQBotClient(config)) {
    client.bus().on(GroupAtMessageCreateEvent.class)     // 【事件】登记必须在 start() 之前，避免漏掉首批事件
            .register(event -> client.group()
                    .replyText(event.getGroupOpenid(), event.getId(), "收到: " + event.getContent()));

    client.start();                                      // 建网关连接：鉴权、心跳、断线重连、会话恢复
}                                                      // try-with-resources 会调 close()：断连 + 卸载插件 + 释放线程与连接池
```

凭证只从环境变量或配置中心取，不要写进代码，也不要在 `application.yml` 里写明文。
`group_openid` / `user_openid` 都来自事件体，不是 QQ 群号或 QQ 号，无法自行推算。

## R1 群聊：被@回复 / 主动推送 / 挂按钮

```java
// 【事件】GROUP_AT_MESSAGE_CREATE（需 Intents.GROUP_AND_C2C_EVENT）
client.bus().on(GroupAtMessageCreateEvent.class)
        .partitionByConversation()                       // 同一个群严格串行，不同群互不阻塞
        .register(event -> {
            String answer = handle(event.getContent());
            // 【接口】被动回复：msg_id 取事件里的 d.id，60 分钟内同一 msg_id 最多回复 5 次
            //（机器人开发者是该群群主或管理员时放宽到 50 次），msg_seq 由 SDK 递增
            client.group().replyText(event.getGroupOpenid(), event.getId(), answer);
        });

// 【事件】群全量消息：GroupMessageCreateEvent 继承 GroupAtMessageCreateEvent，取字段方式一致
client.bus().on(GroupMessageCreateEvent.class)
        .register(event -> log.debug("群消息 {}", event.getContent()));

// 【接口】主动文本，POST /v2/groups/{group_openid}/messages，100 QPS
client.group().sendText(groupOpenid, "公告：今晚 23:00 维护");

// 【接口】文本 + 按钮（点击后推 INTERACTION_CREATE，见 R5）
client.group().sendMessage(groupOpenid,
        MessageRequest.text("点一下签到")
                .setKeyboard(Keyboard.ofRows(List.of(
                        Keyboard.Row.of(new Keyboard.Button()
                                .setId("sign_in")
                                .setRenderData(new Keyboard.RenderData().setLabel("签到").setStyle(1))
                                .setAction(new Keyboard.Action()
                                        .setType(1)                                   // 0=跳转 1=回调 2=指令
                                        .setData("sign_in")
                                        .setPermission(Keyboard.Permission.all())))))));

// 【接口】内嵌格式：@某人、@全体成员（需群管理员）、指令快捷输入
String content = "【公告】" + InlineContent.atEveryone() + " 今晚例会"
        + "\n点名：" + InlineContent.atUser(memberOpenid)
        + "\n快捷指令：" + InlineContent.cmdEnter("签到")
        + "\n可填参数：" + InlineContent.cmdInput("查询", "输入群号", true);
client.group().sendText(groupOpenid, content);
```

## R2 单聊：回复 / 输入中 / 唤醒 / 用户信息 / 群消息私聊回复

```java
// 【事件】C2C_MESSAGE_CREATE
client.bus().on(C2CMessageCreateEvent.class).register(event -> {
    String userOpenid = event.getAuthor().getUserOpenid();
    client.c2c().sendInputNotify(userOpenid, 3);                          // 【接口】"正在输入"提示，1~60 秒
    client.c2c().replyText(userOpenid, event.getId(), "你说的是: " + event.getContent());
                                                                            // 【接口】同一 msg_id 最多回复 4 次
});

// 【接口】主动消息（受平台主动消息配额约束）与互动召回消息（与 msg_id 互斥）
client.c2c().sendText(userOpenid, "任务已完成");
client.c2c().sendWakeupText(userOpenid, "回来聊聊？");

// 【接口】用户基本信息，GET /v2/users/{user_openid}/info，10 QPS；非好友关系返回 err_code=40184001
UserInfo user = client.c2c().getUserInfo(userOpenid);
log.info("用户={} 允许主动消息={}", user.getUsername(), user.getAllowProactiveMsg());

// 【接口】用群消息的 msg_id 私聊回复发送者（2026-11-17 起支持）：要求该用户与机器人是好友关系。
// 时效与次数按群消息规则算（60 分钟、同一 msg_id 5 次，群主/管理员场景 50 次），且与群内回复共用上限，
// 所以同一条群消息别既在群里回、又私聊回一遍——两边加起来才是那几次的额度。
client.bus().on(GroupAtMessageCreateEvent.class).register(event -> {
    String asker = event.getAuthor().getUserOpenid();
    if (asker != null) {
        client.c2c().replyText(asker, event.getId(), "关于你在群里问的问题，私聊说……");
    }
});

// 【事件】好友添加成功后打招呼（FRIEND_ADD / FRIEND_DEL 同族）
client.bus().on(FriendAddEvent.class)
        .register(event -> client.c2c().sendText(event.getOpenid(), "你好，有什么可以帮你？"));
```

## R3 富媒体：图片 / 视频 / 语音 / 文件

官方流程是「先上传拿 `file_info`，再带 `msg_type=7` 发消息」，SDK 按体积自动选路。
`file_type`：1=图片 2=视频 3=语音 4=文件。

```java
// 1) 一步发外链图片（平台代拉转存）
client.group().sendImageByUrl(groupOpenid, "https://example.com/kline.png");

// 2) URL 上传，自己控制后续发消息的请求体
MediaUploadResponse uploaded = client.group().uploadMedia(groupOpenid, MediaUploadRequest.ofUrl(4, "https://example.com/report.pdf"));
client.group().sendMessage(groupOpenid, MessageRequest.media(uploaded.getFileInfo()));

// 3) 二进制直传（官方建议 ≤5MB）
client.group().uploadBinary(groupOpenid, 4, "报表.pdf", Files.readAllBytes(Path.of("/tmp/报表.pdf")));

// 4) 分片上传（大文件推荐：prepare → PUT 分片 → finish → 合并）
client.group().uploadChunked(groupOpenid, 2, "演示.mp4", bytes);

// 5) 本地文件：≤5MB 自动直传，否则自动分片
MediaUploadResponse byFile = client.group().uploadFile(groupOpenid, 4, Path.of("/tmp/报表.pdf"));
log.info("file_uuid={} ttl={}s", byFile.getFileUuid(), byFile.getTtl());

// 单聊侧同名方法把 groupOpenid 换成 userOpenid（文件只能发回单聊）；频道侧走 multipart 直传：
Message msg = client.channel().sendImageFile(channelId, "截图.png", Files.readAllBytes(png),
        ChannelMessageRequest.text("这是本频道的截图"));   // request 传 null 表示只发图
```

上传接口频控 50 QPS；图片/文件与机器人绑定，A 机器人上传的素材不能给 B 机器人用。

## R4 Markdown / 图文卡片 / 素材引图

```java
// 1) 直接写 Markdown 内容
client.group().sendMessage(groupOpenid, MessageRequest.markdown(MessageMarkdown.ofContent("**今日要点**\n> 数据来自 SDK")));

// 2) 官方模板 Markdown：template_id + params（模板需在平台后台存在）
MessageMarkdown tpl = new MessageMarkdown()
        .setTemplateId(1)
        .setParams(List.of(
                new MessageMarkdown.Param("title", List.of("K线日报")),
                new MessageMarkdown.Param("sub-title", List.of("2026-11-21"))));
client.group().sendMessage(groupOpenid, MessageRequest.markdown(tpl));

// 3) 素材引图：prepare → PUT 直传 → complete 三步编排，拿到 qqbot-media:// 引用再拼进 Markdown
MaterialCompleteResponse material = client.material().uploadImage("sample.png", pngBytes);
String image = client.material().markdownImage("示例图", 800, 400, material.getUrl());
client.group().sendMessage(groupOpenid,
        MessageRequest.markdown(MessageMarkdown.ofContent("**分时走势**\n" + image)));
log.info("image_id={} ttl={}", material.getImageId(), material.getTtl());
client.material().deleteImage(material.getImageId());     // 用完删除，释放数量配额（不存在的 id 返回 40035008）

// 4) 图文卡片
client.group().sendMessage(groupOpenid,
        MessageRequest.card(MessageCard.tuwen("标题", "描述", "https://example.com/detail", "https://example.com/cover.png")));

// 5) Markdown 被动回复（2.0.3 起有便捷方法，msg_seq 自动递增）
client.bus().on(GroupAtMessageCreateEvent.class).register(event -> {
    String gid = event.getGroupOpenid();
    String mid = event.getId();
    client.group().replyMarkdown(gid, mid, "**已查到**\n> 收盘价 12.34");
    client.group().replyMarkdownAt(gid, mid, "请复核这张单",
            event.getAuthor().getMemberOpenid());          // 群聊 @人 用 member_openid，不是 user_openid
    client.group().replyMarkdownWithReference(gid, mid, "针对你引用的内容……", refMsgIdx);
    client.group().replyMarkdownWithKeyboard(gid, mid, "## 每日签到", Keyboard.ofTemplate("1070001"));
});
```

> **上面 1)~4) 都不带 `msg_id`，属于主动消息**：吃主动额度（群聊企业认证 Bot 维度 60/qpm、未认证 30/qpm，
> 单关系 20/qpm，每群每天 1000 条），且用户关闭「允许主动发送」后一律失败。
> `msg_id` / `msg_seq` 是请求体顶层字段，**与 `msg_type` 无关**——官方「Markdown + 键盘」示例本身就带它们，
> 所以 Markdown 同样是合法被动回复，只吃回复次数不占主动额度（5) 那批方法即为此准备）。
> 单聊侧对称：`client.c2c().replyMarkdown / replyMarkdownWithReference / replyMarkdownWithKeyboard`（4 次窗口）。
> 传 markdown 后顶层 `content` 必须为空，否则 `22006` / `304061`；群聊**不支持流式**，打字机见 R15。

素材接口单机器人默认 100 张，超限 40035007；`listImages()` 按上传时间倒序，`getTotal()` 拿总数。

## R5 按钮点击回执（必须回执，否则用户端一直转圈）

```java
client.bus().on(InteractionCreateEvent.class).register(event -> {
    var resolved = event.getData() == null ? null : event.getData().getResolved();
    String buttonId = resolved == null ? null : resolved.getButtonId();
    String buttonData = resolved == null ? null : resolved.getButtonData();
    log.info("互动 bot={} type={} button={} data={}", event.botName(), event.getType(), buttonId, buttonData);

    try {
        client.interaction().respondSuccess(event.getId());        // 【接口】PUT /interactions/{id}，50 QPS，同一 id 只能回应一次
    } catch (ApiException e) {
        client.interaction().respond(event.getId(), InteractionApi.CODE_FAILED);   // 见 CODE_SUCCESS/FAILED/FREQUENT/DUPLICATE/NO_PERMISSION/ADMIN_ONLY
    }
});
```

## R6 频道：子频道消息 / 私信

```java
// 【事件】AT_MESSAGE_CREATE（公域）/ MESSAGE_CREATE（私域）/ DIRECT_MESSAGE_CREATE 统一投递为 ChannelMessageEvent
client.bus().on(ChannelMessageEvent.class).register(event -> {
    Message message = event.getMessage();
    client.channel().sendMessage(message.getChannelId(),
            ChannelMessageRequest.text("收到：" + message.getContent()).setMsgId(message.getId()));
            // 【接口】每子频道 5 条/秒；被动回复的 msg_id 在 5 分钟内有效，频道消息没有 msg_seq
});

// 【接口】主动发言（content / embed / ark / image / markdown 至少要有一个）
client.channel().sendMessage(channelId, ChannelMessageRequest.text("频道公告"));

// 【接口】私信：先建会话拿 guild_id，再往那个私信频道发消息
Dms dms = client.channel().createDms(recipientId, sourceGuildId);
client.channel().sendDms(dms.getGuildId(), ChannelMessageRequest.text("私信内容"));
client.channel().recallDms(dms.getGuildId(), messageId, true);     // hideTip=true 隐藏撤回小灰条
```

## R7 撤回 / 引用回复 / 用 event_id 回复

```java
client.group().recall(groupOpenid, messageId);                     // 【接口】10 QPS，仅支持 2 分钟内；管理员机器人可撤回群成员消息
client.c2c().recall(userOpenid, messageId);
client.channel().recall(channelId, messageId, false);

// 撤回失败按错误码分流（官方 2026-11-27 起区分「被其他成员撤回」与「被本机器人撤回」）
try {
    client.group().recall(groupOpenid, messageId);
} catch (ApiException e) {
    if (e.isRecalledByOtherMember()) {          // 40064009 已被其他成员撤回，别当成自己的失败
        log.info("消息已被群成员撤回");
    } else if (e.isAlreadyRecalledByBot()) {    // 40064010 本机器人已撤回过，重复操作
        log.info("重复撤回，忽略");
    } else if (e.isRecallWindowExceeded()) {    // 40064004 超出发送后 2 分钟
        log.warn("超出撤回时限");
    } else {
        throw e;                                // 40061001 参数无效 / 40062003 无权限 / 50065001 可重试
    }
}

// 引用某条消息回复
client.group().sendMessage(groupOpenid,
        MessageRequest.text("针对你这个问题").setMessageReference(V2MessageReference.of(messageId)));
        // message_reference 与 msg_id 可同时携带（官方富媒体示例即如此）；Markdown 版直接
        // client.group().replyMarkdownWithReference(groupOpenid, msgId, "**…", refMsgIdx)

// 没有 msg_id 时（例如从别的链路触发的回复）可带事件外层 id
client.group().sendMessage(groupOpenid, MessageRequest.text("回执").setEventId(event.getEventId()));
```

## R8 异步：不阻塞事件线程 / 并发批量

部分方法提供 `CompletableFuture<T> xxxAsync(同参数)`——api-reference.md 第一节的 `+async` 标记就是它，
**没有标注的只有同步版**（`sendText` / `replyText` / 上传类都没有异步版）。

```java
List<CompletableFuture<SendMessageResponse>> futures = groupOpenids.stream()
        .map(id -> client.group().sendMessageAsync(id, MessageRequest.text("维护通知")))
        .toList();

CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
        .whenComplete((v, ex) -> log.info("批量推送完成，失败={} 条",
                futures.stream().filter(CompletableFuture::isCompletedExceptionally).count()));

// 无响应体的接口返回 CompletableFuture<Void>
client.group().recallAsync(groupOpenid, messageId).join();
```

事件处理器跑在 SDK 的事件线程池（默认 4 线程，`eventThreads` 可调）。只有同步版的方法要放到
自己的线程池里调，或用 `EventContext#runLater` 挪到善后线程，否则同分区的后续事件会排队。

## R9 Spring Boot 3 接入：两级配置

```xml
<dependency>
    <groupId>cn.meilinkj.qqbot</groupId>
    <artifactId>qqbot-sdk-spring-boot-starter</artifactId>
    <!-- 版本参考 Maven 仓库最新版本 -->
</dependency>
```

```yaml
# application.yml —— app-id/app-secret 用占位符引用环境变量，绝不写明文
qqbot:
  enabled: true                    # 关掉整套装配
  attach-at-startup: true          # 就绪后挂配置源（挂载即建实例，按各自 autoStart 连接）；bots 留空则跳过挂载
  fail-on-unknown-bots: false      # 注解里的实例名不存在时是否让启动失败（默认只告警）
  shared:                          # 全局默认，所有实例共用
    intents: 33554432              # Intents.GROUP_AND_C2C_EVENT 的位值
    requests-per-second: 20
    event-threads: 4
  bots:                            # 实例级：写了就覆盖 shared，没写的回落 shared，再回落 SDK 默认
    main:
      app-id: ${QQBOT_MAIN_APP_ID}
      app-secret: ${QQBOT_MAIN_APP_SECRET}
    backup:
      app-id: ${QQBOT_BACKUP_APP_ID}
      app-secret: ${QQBOT_BACKUP_APP_SECRET}
      passive: true                # 备机：网关照连、生命周期照报，业务事件丢弃
      auto-start: false
      tags:
        role: backup
```

starter 装配的 Bean 是 `QQBotManager`（外加 `QQBotConfigSource`），**没有** `QQBotClient` Bean：
发消息请从实例上取客户端。

```java
@Service
public class NotifyService {

    private final QQBotManager manager;

    public NotifyService(QQBotManager manager) {
        this.manager = manager;
    }

    public void push(String groupOpenid, String text) {
        manager.get("main").client().group().sendText(groupOpenid, text);   // 指定实例
        // manager.first().client()...                                      // 只有一台机器人时的便捷写法
        // manager.names(); manager.describe();                             // 运行期清单与诊断快照
    }
}
```

配了实例名但缺凭证时启动即报错并列出实例名，不会连上半个机器人。

**`qqbot.bots` 一段都不写也是合法形态**：应用带着零台机器人正常启动，此时不挂 properties 配置源，
实例由管理界面在运行期补进来（`@QQBotListener` 不用为重写——装配监听器会把订阅自动补到新实例上）。

```java
@RestController
@RequestMapping("/admin/bots")
public class BotAdminController {

    private final QQBotManager manager;

    public BotAdminController(QQBotManager manager) {
        this.manager = manager;
    }

    /** 界面新增一台：实例建好即按 autoStart 连网关，凭证只从请求参数进来、不要落日志。 */
    @PostMapping
    public String add(@RequestParam String name, @RequestParam String appId, @RequestParam String appSecret) {
        QQBotConfig config = QQBotConfig.builder(appId, appSecret)
                .intents(Intents.of(Intents.GROUP_AND_C2C_EVENT))
                .build();
        manager.add(QQBotDefinition.builder(name, config).build());
        return manager.describe();
    }

    /** 改凭证/改参数：同名重建，会先断开旧连接，注意选在低峰期。 */
    @PutMapping("/{name}")
    public String update(@PathVariable String name, @RequestParam String appId, @RequestParam String appSecret) {
        manager.update(QQBotDefinition.builder(name, QQBotConfig.builder(appId, appSecret).build()).build());
        return manager.get(name).status().name();
    }

    /** 界面删除一台：断网关并释放实例。 */
    @DeleteMapping("/{name}")
    public boolean remove(@PathVariable String name) {
        return manager.remove(name);
    }
}
```

两种动态管理方式**二选一**，别混用：

- **不挂配置源**（yml 留空 + `manager.add/update/remove`）：手工改动就是最终状态，长期有效；
- **挂配置源**（yml 里有 `qqbot.bots`，或自定义/内置 `QQBotConfigSource` 推送）：实例清单以配置源为准，
  手工 `add` 的那台不在源里，下一次推送会被同步掉（SDK 会打 WARN）。数据库型系统应该让源接管，
  界面保存后写库并推 `definitionsChanged(load())`，见 R20。

## R10 注解式订阅、拦截、生命周期（starter 专属）

```java
@Component
@Order(100)                                        // Bean 上的 @Order 是这组登记的默认顺序
public class EchoListener {

    @QQBotListener(GroupAtMessageCreateEvent.class)                       // 事件类型可省略，取方法参数类型
    public void onGroupAt(GroupAtMessageCreateEvent event) {
        event.bot().client().group().replyText(event.getGroupOpenid(), event.getId(), "回声: " + event.getContent());
    }

    @QQBotListener                                      // 双参数形态：第二个参数给 EventContext
    public void onC2C(C2CMessageCreateEvent event, EventContext ctx) {
        log.info("分发耗时={}ms", ctx.elapsedMillis());
    }

    @QQBotListener(value = {GroupMessageCreateEvent.class, C2CMessageCreateEvent.class},
            bots = "main", byConversation = true)      // 只挂到名为 main 的实例；同会话严格串行
    public void countQuiet(BotEvent event) {
        log.debug("命中事件 {}", event.getEventType());
    }
}

@Component
@Order(10)
public class SensitiveWordInterceptor {

    @QQBotInterceptor(value = GroupAtMessageCreateEvent.class, failClosed = true)   // 判不出来就当拦下
    public Decision blockSensitive(GroupAtMessageCreateEvent event, EventContext ctx) {
        String content = event.getContent();
        return content != null && content.contains("屏蔽")
                ? Decision.block("内容含敏感词")
                : Decision.proceed();
    }
}

@Component
public class GatewayHealthIndicator {

    @QQBotLifecycle
    public void onConnected(GatewayLifecycleEvent.Connected connected, QQBot bot) {
        log.info("[{}] 网关就绪 session={} resumed={}", bot.name(), connected.sessionId(), connected.resumed());
    }

    @QQBotLifecycle({GatewayLifecycleEvent.Fatal.class, GatewayLifecycleEvent.Shutdown.class})
    public void onStopped(GatewayLifecycleEvent event, QQBot bot) {
        if (event instanceof GatewayLifecycleEvent.Fatal fatal) {
            log.error("[{}] 不可恢复 code={}，修好后需显式 bot.start()", bot.name(), fatal.code());
        }
    }
}
```

一个带注解的 Bean 会被合成成一个插件，id 就是 Bean 名，可整体停用：`bot.plugins().disable("echoListener")`。
接口式的 `GatewayLifecycleListener` 不在自动装配范围内，需要自己在实例上新挂（见 R20）。

## R11 错误分类与审核分流

```java
try {
    client.group().sendText(groupOpenid, "hello");
} catch (ApiException e) {                          // HTTP 层：带 errCode / httpStatus / traceId / rawBody
    if (e.isRateLimited()) {                        // 429：SDK 不自动重试（官方 2026-12-18 把频控排除在可重试白名单外，无限重试会被暂停该接口能力）
        log.warn("触发频控，需业务侧降速 trace={}", e.getTraceId());
    } else if (e.isRetryable()) {                   // 仅 50000000~59999999 与 40011027，SDK 已按指数退避/换凭证重试过
        log.warn("服务端错误重试后仍失败 errCode={}", e.getErrCode());
    } else if (e.isPendingAudit()) {                // 304023/304024：已提交，等人工审核，结果走 MESSAGE_AUDIT_* 事件
        log.info("消息待审核");
    } else {
        log.error("接口失败 http={} errCode={} trace={}", e.getHttpStatus(), e.getErrCode(), e.getTraceId());
    }
} catch (QQBotAuthException e) {                    // 鉴权/凭证类：isFatal() 为真时重试无意义
    log.error("鉴权失败 platformCode={} fatal={}", e.getPlatformCode(), e.isFatal());
}

// 【事件】审核结果：MESSAGE_AUDIT_PASS / MESSAGE_AUDIT_REJECT 都投递为 MessageAuditedEvent
client.bus().on(MessageAuditedEvent.class).register(event -> {
    MessageAudited audited = event.getAudited();
    if (event.isPass()) {
        log.info("审核通过 message={}", audited.getMessageId());
    } else {
        log.warn("审核驳回 message={} channel={} 时间={}", audited.getMessageId(), audited.getChannelId(), audited.getAuditTime());
    }
});
```

重试判据（`ApiException.isServerError()` / `isTokenInvalid()` / `isRetryable()`）对齐官方
[错误处理与重试策略](https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/api-call-guide.html)：只有服务端内部错误
`50000000~59999999` 走指数退避重试，`40011027` 先重新获取 access_token 再重试，其余 err_code（含 429 与各业务频控码）
一律立即抛出。重试消息类接口时 SDK 复用同一份请求体，即同一 `msg_id` + `msg_seq`——官方要求重发必须复用这个组合（平台按组合去重）。

网关侧的错误看关闭码：`WsCloseCode.canResume(code)`（仅 4008/4009 可 RESUME）、
`canIdentify(code)`、`isConfigFatal(code)`（改配置或补权限才会好，重连不自愈）、
`isFatal(code)`（4914 已下架 / 4915 已封禁，必须停止连接）。

## R12 原始事件兜底 / 未建模事件

```java
// 按官方事件名登记，拿到的是事件体 d（JsonNode）——官方新增事件还没建模时用这个
client.bus().onRaw("GROUP_ADD_ROBOT", node -> log.info("机器人进群 {}", node));
client.bus().onRaw("GROUP_DEL_ROBOT", 200, node -> log.info("机器人被移出群 {}", node));   // 可指定顺序

// GUILD_MEMBER_* / MESSAGE_REACTION_* / FORUM_* / AUDIO_* 投递为 GenericEvent，字段自己从 getRaw() 取
client.bus().on(GenericEvent.class).register(event -> {
    JsonNode d = event.getRaw();
    log.info("事件 {} op_type={} guild={}", event.getEventType(), d.path("op_type").asText(), d.path("guild_id").asText());
});
```

## R13 群聊管理（`client.groupManage()`，官方 17 个接口）

```java
GroupInfo info = client.groupManage().getGroupInfo(groupOpenid);                 // GET，30 QPS，白名单开放
                                                                                   // 2026-12-11 起多了 ownerOpenid / ownerUnionOpenid
Page<GroupMember> members = client.groupManage().getGroupMembers(groupOpenid, null);   // 60 QPM，单页最多 30
while (members.hasNext()) {                                                       // 游标翻页，nextCursor 回填
    members = client.groupManage().getGroupMembers(groupOpenid, members.getNextCursor());
}
GroupMember one = client.groupManage().getGroupMember(groupOpenid, memberOpenid);

// 群公告 + 入群须知（官方 2026-12-11 新增 GET /v2/groups/{group_openid}/announces，30 QPS，白名单开放）
Page<GroupAnnouncement> announces = client.groupManage().getAnnounces(groupOpenid, null, null);   // limit 默认 10、最大 50
announces.getItems().forEach(a -> log.info("{} read={} pinned={}",
        "instruction".equals(a.getType()) ? "入群须知" : "公告", a.getReadCount(), a.getPinned()));
// type 只有 announcement / instruction；按发布时间倒序，官方说入群须知只在首页出现且排最前；next_cursor 为空即没有更多
while (announces.hasNext()) {
    announces = client.groupManage().getAnnounces(groupOpenid, announces.getNextCursor(), null);
}

client.groupManage().batchRemoveMembers(groupOpenid, List.of(memberOpenid));      // 单次最多 20 人，成功返回 "success"
client.groupManage().operateBlacklist(groupOpenid, BlacklistUserRequest.add(List.of(memberOpenid)));
client.groupManage().operateBlacklist(groupOpenid, BlacklistUserRequest.remove(List.of(memberOpenid)));
Page<BlacklistEntry> blacklist = client.groupManage().getBlacklistMembers(groupOpenid, null, 20);

MuteSetting mute = client.groupManage().getMuteSetting(groupOpenid);
client.groupManage().setGroupMute(groupOpenid, MuteSettingRequest.muteTo(memberOpenid, "1893456000"));  // 需群管理员/群主
client.groupManage().setGroupMute(groupOpenid, MuteSettingRequest.unmute(memberOpenid));
```

## R14 群成员事件与入群申请审批（Intents.GROUP_MEMBER_EVENT = 1<<24）

```java
client.bus().on(GroupMemberAddEvent.class)
        .register(event -> client.group().sendText(event.getGroupOpenid(),
                "欢迎 " + event.getMemberOpenid() + " 加入"));
client.bus().on(GroupMemberRemoveEvent.class)
        .register(event -> log.info("退群 group={} member={}", event.getGroupOpenid(), event.getMemberOpenid()));

// 【事件】入群申请 → 【接口】审批
client.bus().on(GroupJoinRequestEvent.class).register(event -> {
    String verify = event.getVerifyInfo() == null ? "" : event.getVerifyInfo().getVerifyMessage();
    boolean ok = verify.contains("同事");
    client.groupManage().approveJoinRequest(event.getGroupOpenid(), event.getMemberOpenid(),
            ok ? JoinApprovalOpRequest.approve(event.getJoinRequestId())
               : JoinApprovalOpRequest.decline(event.getJoinRequestId(), "不符合入群条件", true));  // 拒绝并可同时拉黑
});

// 批量拉取待审批（30 QPM，limit 默认 20、最大 50）
client.groupManage().getJoinRequests(groupOpenid, null, 20).getItems()
        .forEach(req -> client.groupManage().approveJoinRequest(groupOpenid, req.getMemberOpenid(),
                JoinApprovalOpRequest.approve(req.getJoinRequestId())));

// 自动审批策略（60 QPM，最多 20 个）
StrategyOperateResult created = client.groupManage().createJoinApprovalStrategy(
        JoinApprovalStrategyRequest.ofGroupOpenids(List.of(groupOpenid)));
client.groupManage().updateJoinApprovalStrategy(strategyId,
        new JoinApprovalStrategyUpdateRequest().setIsEnable("1").setRemark("默认通过"));
client.groupManage().operateJoinApprovalWhitelist(strategyId, StrategyWhitelistUsersRequest.add(List.of("10001")));
client.groupManage().executeJoinApprovalStrategy(strategyId);   // 异步执行，官方口径约 10 分钟
client.groupManage().deleteJoinApprovalStrategy(strategyId);
```

## R15 单聊流式（打字机）回复

官方口径：首片**不带** `stream_msg_id`，响应里的 `id` 就是它；后续分片带上该 ID 并把 `index` 递增；
结束片把 `input_state` 置 10。50 QPS，改已下发前缀要用 replace 模式，否则 40007；频率超限 50002。
`input_state` 自 2026-12-18 起还有 11（自动建议生成中）与 20（消息发送完成）。

```java
client.c2c().sendInputNotify(userOpenid, 10);                                            // 先亮"输入中"

StreamMessageRequest request = StreamMessageRequest.appendText(msgId, "正在");          // 首片
StreamMessageResponse first = client.c2c().sendStream(userOpenid, request);
String streamMsgId = first.getId();                                                     // 后续分片要用它
log.info("首片完成 stream_msg_id={} 剩余可填={}", streamMsgId, first.getRemainMsgLen());

int index = 1;
for (String chunk : List.of("汇总", "今日", "行情", "…")) {
    Thread.sleep(200);                                                                  // 分片之间留间隔，避开频控
    client.c2c().sendStream(userOpenid, request.setStreamMsgId(streamMsgId)
            .setInputMode(StreamMessageRequest.INPUT_MODE_APPEND)
            .setContentRaw(chunk)
            .setIndex(index++));
}
client.c2c().sendStream(userOpenid, request.setStreamMsgId(streamMsgId)
        .setContentRaw("").setIndex(index).finish());                                   // finish() = input_state 10
```

整段重写用 `StreamMessageRequest.replaceMarkdown(msgId, 全文)`。

## R16 自定义菜单与指令面板（`client.menu()` / `client.panel()`）

```java
// 全局自定义菜单（仅单聊场景生效）：GET 30 QPM、PUT 5 QPM，最多 10 个菜单项
MenuResponse current = client.menu().getMenu();
VersionResponse version = client.menu().setMenu(Menu.of(
        MenuItem.sendMessage("签到", "签到"),
        MenuItem.link("官网", "https://example.com"),
        MenuItem.submenu("更多", List.of(SubMenuItem.sendMessage("帮助", "帮助"))),
        MenuItem.toggle("接收提醒", "notify_switch", true)));       // 开关状态变化走 INTERACTION_CREATE

// 指令面板：/v2/panels 六个接口
Page<PanelRecord> list = client.panel().getPanels("c2c");                 // scope 取 c2c / group / channel / dm
String panelId = client.panel().createPanel(PanelCreateRequest.forUsers(
        Panel.of(PanelItem.command("查行情", "返回今日行情"), PanelItem.link("帮助", "https://example.com/help")),
        List.of(userOpenid)));
PanelRecord detail = client.panel().getPanel(panelId);                    // specific 面板会带关联 user/group openid（最多 1000）
client.panel().updatePanel(panelId, Panel.of(PanelItem.command("新指令", "描述")));   // 覆盖元素列表，不动关联对象
client.panel().updatePanelTarget(panelId, PanelTargetRequest.addUsers("openid_a", "openid_b"));
client.panel().deletePanel(panelId);
```

面板最多 20 个；创建类错误码：40030011（scope 非法）、40030012（target_type 非法）、40030013（数量超限）、40030015（元素类型非法）。
菜单类错误码：40030008（URL 非 https）、40030014（type 非法）、40030016（必填缺失）、40030020（内容安全风险）。

## R17 频道与子频道管理（`client.channelManage()`，需管理员权限）

```java
Guild guild = client.channelManage().getGuild(guildId);
List<Channel> channels = client.channelManage().getChannels(guildId);        // 官方本页无分页，一次返回全部
Channel created = client.channelManage().createChannel(guildId, ChannelCreateRequest.text("新讨论区"));
client.channelManage().createChannel(guildId, ChannelCreateRequest.voice("语音房"));
client.channelManage().createChannel(guildId, ChannelCreateRequest.category("分组", 1));

Channel detail = client.channelManage().getChannel(created.getId());
client.channelManage().updateChannel(created.getId(), ChannelUpdateRequest.rename("讨论区 1"));
client.channelManage().updateChannel(created.getId(), ChannelUpdateRequest.move(3, categoryId));   // 排序/换分组同样走本接口
client.channelManage().deleteChannel(created.getId());                      // 不可恢复，成功触发 CHANNEL_DELETE
```

每个调用都 50 QPM 级别（官方标 50 QPS），机器人需先被设为频道管理员。

## R18 频道发言管理（`client.guildSpeak()`）

```java
GuildMessageSetting setting = client.guildSpeak().getMessageSetting(guildId);   // 机器人在频道内的消息频率设置

client.guildSpeak().muteAll(guildId, GuildMuteRequest.muteSeconds("3600"));     // 全员禁言（非管理员）
client.guildSpeak().muteAll(guildId, GuildMuteRequest.unmute());                // 解除全员禁言
client.guildSpeak().muteMember(guildId, userId, GuildMuteRequest.muteUntil("1893456000"));
client.guildSpeak().muteMembers(guildId, GuildMuteRequest.muteSeconds("600")
        .setUserIds(List.of(userIdA, userIdB)));                               // 批量：同一路径，靠 user_ids 区分
GuildMuteResult result = client.guildSpeak().muteMembers(guildId,
        GuildMuteRequest.muteSeconds(GuildMuteRequest.UNMUTE).setUserIds(List.of(userIdA)));  // 批量解除：时长传 "0"
```

`mute_all` 与 `mute_members` 同走 `PATCH /guilds/{guild_id}/mute`：**全员禁言的请求体不得带 `user_ids`**，
带了就是批量语义。

## R19 频道成员、身份组与子频道权限

```java
// 成员
Integer online = client.guildMember().getChannelOnlineNums(channelId);          // 音视频/直播子频道
List<Member> all = client.guildMember().getGuildMembers(guildId, after, 100);   // after 游标分页
Member one = client.guildMember().getGuildMember(guildId, userId);
client.guildMember().deleteGuildMember(guildId, userId, GuildMemberDeleteRequest.of(true, 7));   // 加入黑名单并删 7 天历史消息

// 身份组
GuildRoles roles = client.guildRole().getGuildRoles(guildId);                   // 一次返回全部
RoleCreateResult created = client.guildRole().createGuildRole(guildId,
        GuildRoleRequest.of("运营", 0xFF0000FFL, 1));                       // color 为 ARGB HEX 转十进制，hoist=1 在成员列表单独展示
client.guildRole().updateGuildRole(guildId, roleId, GuildRoleRequest.of("新名", null, null));   // 只改传入字段
client.guildRole().addRoleMember(guildId, userId, roleId);                      // role_id=5（管理员）需带子频道
client.guildRole().addRoleMember(guildId, userId, roleId, GuildMemberRoleRequest.ofChannel(channelId));
client.guildRole().removeRoleMember(guildId, userId, roleId);
client.guildRole().deleteGuildRole(guildId, roleId);

// 子频道权限（add/remove 是位图字符串，成功 204）
ChannelPermissions userPerm = client.channelPermission().getUserPermissions(channelId, userId);
client.channelPermission().updateUserPermissions(channelId, userId, ChannelPermissionUpdateRequest.of("1025", "0"));
client.channelPermission().updateRolePermissions(channelId, roleId, ChannelPermissionUpdateRequest.of("0", "1025"));
```

## R20 多机器人：运行期增删改、主备切换

```java
QQBotConfig mainConfig = QQBotConfig.builder(
        System.getenv("QQBOT_MAIN_APP_ID"), System.getenv("QQBOT_MAIN_APP_SECRET")).build();
QQBotConfig backupConfig = QQBotConfig.builder(
        System.getenv("QQBOT_BACKUP_APP_ID"), System.getenv("QQBOT_BACKUP_APP_SECRET")).build();

InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource();
source.put(QQBotDefinition.builder("main", mainConfig)
        .autoStart(true)
        .tag("role", "primary")
        .build());

try (QQBotManager manager = new QQBotManager()) {
    // 实例加入时先装插件、挂生命周期回调，再连网关：连接建立那一刻订阅已就位
    manager.addListener(new QQBotManagerListener() {
        @Override
        public void onBotAdded(QQBot bot) {
            bot.plugins().register(new BlacklistPlugin());
            bot.client().onGatewayLifecycle(new GatewayLifecycleListener() {
                @Override
                public void onConnected(String sessionId, boolean resumed) {
                    log.info("[{}] 网关就绪 session={} resumed={}", bot.name(), sessionId, resumed);
                }

                @Override
                public void onFatal(int code, String message) {
                    log.error("[{}] 不可恢复 code={}：修复后显式 bot.start()", bot.name(), code);
                }
            });
            bot.bus().on(GroupAtMessageCreateEvent.class)
                    .register(event -> event.bot().client()        // 事件自带来源实例，多机器人不会串凭证
                            .group().replyText(event.getGroupOpenid(), event.getId(), "回声"));
        }

        @Override
        public void onBotRemoved(QQBot bot) {
            log.info("[{}] 实例已释放", bot.name());
        }
    });

    manager.attach(source);           // 挂载即全量同步一次，并订阅后续变更
    manager.startAll();

    QQBotManager.Diff diff = manager.sync(List.of(                 // 手动增量同步，diff 告诉你动了哪几台
            QQBotDefinition.builder("main", mainConfig).autoStart(true).passive(false).build(),
            QQBotDefinition.builder("backup", backupConfig).autoStart(true).passive(true).build()));
    log.info("新增={} 更新={} 删除={} 未变={}",
            diff.added(), diff.updated(), diff.removed(), diff.unchanged());

    manager.get("backup").passive(false);                          // 运行期主备互换：翻一个开关即可
    log.info("\n{}", manager.describe());                           // 全部实例的状态、登记与插件清单
}
```

- `QQBotDefinition` 判定"变没变"看 `equals`（内含 `QQBotConfig` 全字段），只有真变化的实例会被重建，其余保持连接。
- 想接数据库/Nacos/配置中心，实现 `QQBotConfigSource.load()` + `onChange(...)`，在配置变化时推送**全量**定义即可。
- 自定义配置源 Bean 一旦提供，starter 就不再装配基于 `application.yml` 的那个（`@ConditionalOnMissingBean(QQBotConfigSource.class)`）。
- 只想「先起服务、界面上再加机器人」：不挂配置源就行——`new QQBotManager()` 或 `qqbot.bots` 留空，
  之后 `manager.add(QQBotDefinition...)`；此时手工改动就是最终状态，不会被同步覆盖（见 R9 的管理接口写法）。

## R21 功能插件：整装卸、顺序、可停用

```java
public class BlacklistPlugin implements QQBotPlugin {

    private final Set<String> blocked = ConcurrentHashMap.newKeySet();

    @Override
    public String id() {
        return "blacklist";                    // 同一台机器人上唯一
    }

    @Override
    public int order() {
        return 10;                             // 数字小的先判定；插件内登记默认继承这个顺序
    }

    @Override
    public boolean required() {
        return true;                           // 安全类插件：disable/unregister 直接报错，防误操作
    }

    @Override
    public void bind(QQBotScope scope) {       // 只声明订阅与拦截，不要在这里做阻塞初始化
        scope.intercept(GroupAtMessageCreateEvent.class)
                .failClosed(true)
                .partitionByConversation()
                .register((event, ctx) -> {
                    String member = event.getAuthor() == null ? null : event.getAuthor().getMemberOpenid();
                    if (member == null || !blocked.contains(member)) {
                        return Decision.proceed();
                    }
                    ctx.put("blacklist-hit", member);
                    return Decision.block("黑名单成员");
                });
    }

    @Override
    public void onEnable(QQBot bot) {
        // 装上新启用时预热；抛异常会回滚本次安装
    }

    @Override
    public void onDisable(QQBot bot) {
        // 收尾：刷写计数、关闭线程。超过 5 秒未返回会告警并继续
    }
}

// 装配（编程式）
bot.plugins().register(new BlacklistPlugin());
bot.plugins().disable("blacklist");             // 关开关：登记还在，只是不再派发
bot.plugins().enable("blacklist");
bot.plugins().unregister("blacklist");          // 卸载：撤销该插件的全部登记
log.info(bot.plugins().describe());             // 已装插件与登记清单
```

Spring 侧把插件声明成 `QQBotPlugin` Bean 即可，starter 会在容器就绪阶段装到每台实例上，
后续 `manager.add()` 新增的实例也会补装。

## R22 事件总线进阶：顺序、待决、句柄、统计

```java
QQBotEventBus bus = client.bus();

// 分发顺序固定：去重（0 号拦截器）→ 拦截器链 → 处理器 → 原始监听。拦下后，后两级都收不到。
bus.on(GroupAtMessageCreateEvent.class).order(100).partitionByConversation()
        .register(event -> log.info("content={}", event.getContent()));

bus.on(GroupMessageCreateEvent.class, C2CMessageCreateEvent.class)      // 合并订阅：一条事件对一次登记最多命中一次
        .register((BotEvent event) -> log.info("命中 {}", event.getEventType()));

bus.intercept(GroupAtMessageCreateEvent.class).order(10).failClosed(true)
        .register((event, ctx) -> {
            ctx.put("audit.reason", "内容放行");                          // 传给后续处理器
            return Decision.proceed();
        });

// 待决：结论来自别的线程；期间该分区通道被占用，超过 decisionTimeoutMs（默认 2000ms）按 failClosed 取向定论
bus.intercept(GroupAtMessageCreateEvent.class).order(20)
        .partitionKey(GroupAtMessageCreateEvent::getGroupOpenid)
        .failClosed(true)
        .register((event, ctx) -> {
            DecisionHandle handle = new DecisionHandle();
            pool.execute(() -> {
                if (remoteAllows(event)) {
                    handle.proceed();
                } else {
                    handle.block("远端黑名单命中");
                }
            });
            return Decision.pending(handle);
        });

// 提前放行，把慢工作挪到善后线程池，别占着分区通道
bus.intercept(C2CMessageCreateEvent.class).register((event, ctx) -> {
    DecisionHandle handle = new DecisionHandle();
    handle.proceed();
    ctx.runLater(() -> save(event));              // 队列满或总线已关闭时任务会被丢弃并计数
    return Decision.pending(handle);
});

// 需要读 EventContext 的处理器：实现双参数重载（lambda 只能拿到事件本身）
bus.on(GroupAtMessageCreateEvent.class).register(new QQBotEventHandler<GroupAtMessageCreateEvent>() {
    @Override
    public void onEvent(GroupAtMessageCreateEvent event) {
    }

    @Override
    public void onEvent(GroupAtMessageCreateEvent event, EventContext ctx) {
        log.info("拦截链结论={} 耗时={}ms", ctx.get("audit.reason"), ctx.elapsedMillis());
    }
});

QQBotHandle noisy = bus.on(GroupMessageCreateEvent.class).register(event -> log.debug("{}", event.getContent()));
noisy.setEnabled(false);      // 临时停：登记还在
noisy.setEnabled(true);
noisy.close();               // 彻底撤销，重复调用无副作用

log.info("登记清单：\n{}", bus.describe());
log.info("统计 {} 去重 checked={} duplicated={}", bus.stats(), bus.dedupe().checked(), bus.dedupe().duplicated());
```

去重默认关闭，需要时 `QQBotConfig.builder(...).dedupeEnabled(true)`（窗口 `dedupeTtlMs` 默认 300000，
容量 `dedupeMaxEntries` 默认 4096）。事件队列 `eventQueueCapacity` 默认 512（下限 16），
队列满时**丢新到的事件**并计数；停机时 `shutdown()` 会等在队事件跑完，超过 3000 毫秒计入丢弃。

## R23 其余频道能力：精华 / 表态 / 日程 / 音频 / 帖子 / 授权链接

```java
// 精华消息（单频道上限 20 条，只有可见消息可设为精华）
PinsMessage pins = client.pin().addPin(channelId, messageId);              // 返回当前全部精华 id
client.pin().removePin(channelId, messageId);
client.pin().removeAllPins(channelId);                                     // message_id 传 all

// 表情表态（仅频道场景，成功 204；只能删自己发表的表态）
client.reaction().addReaction(channelId, messageId, 1, "emoji_id");
client.reaction().removeReaction(channelId, messageId, 1, "emoji_id");

// 日程：【已下线】官方 2026-12-23 起把日程 5 个接口页面全部标为已下线，说明仅作历史资料，不要再用于新接入（官方无替代接口）
// 以下写法仅为兼容存量代码保留（since 为毫秒时间戳，不带返回当天）
List<Schedule> today = client.schedule().getSchedules(channelId);
Schedule created = client.schedule().createSchedule(channelId,
        ScheduleRequest.of("周会", startMs, endMs));
client.schedule().updateSchedule(channelId, created.getId(), ScheduleRequest.of("周会改期", startMs, endMs));
client.schedule().deleteSchedule(channelId, created.getId());

// 音频：先上麦再播
client.channelAudio().putMic(channelId);
client.channelAudio().audioControl(channelId, AudioControl.play("https://example.com/a.mp3", "正在播放"));
client.channelAudio().audioControl(channelId, AudioControl.pause());
client.channelAudio().audioControl(channelId, AudioControl.resume());
client.channelAudio().audioControl(channelId, AudioControl.stop());
client.channelAudio().deleteMic(channelId);

// 帖子：创建返回异步 task_id，最终结果看 FORUM_PUBLISH_AUDIT_RESULT 事件
client.thread().publishThread(channelId, ThreadPublishRequest.of("标题", "正文", ThreadPublishRequest.FORMAT_MARKDOWN));
client.thread().getThreads(channelId);
client.thread().deleteThread(channelId, threadId);

// 接口权限：授权链接发出后，最终需频道管理员在客户端点击确认（默认每频道每天 3 条）
client.apiPermission().getApiPermissions(guildId);
client.apiPermission().createApiPermissionDemand(guildId,
        ApiPermissionDemandRequest.of(channelId, "/channels/{channel_id}/messages", "POST"));

// 频道公告：【已下线】官方 2026-12-18 起把「创建/删除频道公告」两页标为已下线，说明仅作历史资料，不要再用于新接入
// 群公告（群聊场景）走 client.groupManage().getAnnounces(...)，见 R13
client.announcement().createAnnouncement(guildId, GuildAnnouncementRequest.message(channelId, messageId));
client.announcement().deleteAnnouncement(guildId, messageId);
client.announcement().deleteRecommendChannelAnnouncements(guildId);

// 机器人自身信息与接入点
BotInfo botInfo = client.bot().getBot();                                   // GET /users/@me
List<BotGuild> guilds = client.bot().getGuilds(null, null, 100);
ShareLinkResponse link = client.bot().generateShareLink("callback-data");  // 加好友链接，callbackData ≤32 字符
GroupBotState state = client.bot().getGroupBotState(groupOpenid);           // 30 QPS，白名单开放
state.getAdminPermissions();                                                 // 2026-12-11 起：remove_member / recall_others_message / at_all_members + groupAuthorized
GatewayBotInfo gw = client.gatewayInfo().getGatewayBot();                   // 多分片部署前先看建议的 numShards
```

## R24 单聊自动建议 `suggest_prompt`（官方 2026-12-18 新增）

自动建议是消息下方可点击的建议条，用户点击后直接作为消息发出。**只有单聊接口支持**：
`POST /v2/users/{user_openid}/messages` 的文本（msg_type=0）与 Markdown（msg_type=2）消息，以及
`POST /v2/users/{user_openid}/stream_messages`；官方发送群聊消息页未定义该字段，群聊请求不要带。
限制：一条消息最多 3 条、每条最多 20 个汉字、不能为空（SDK 在 setter 里校验条数与非空，超限的官方 err_code 未公布）。

```java
// 【接口】普通单聊消息带建议：suggest_prompt 是请求体顶层字段，元素结构只有 text
client.c2c().sendMessage(userOpenid, MessageRequest.markdown(MessageMarkdown.ofContent("今天想看点什么？"))
        .replyTo(msgId, 1)
        .suggestPrompt("讲个笑话", "推荐部电影", "今日天气"));

// 【接口】流式打字机：带建议时收尾片必须用 input_state=20（消息发送完成），不能再发 input_state=10
StreamMessageRequest request = StreamMessageRequest.replaceMarkdown(msgId, "今天天气晴，适合出门。");
StreamMessageResponse first = client.c2c().sendStream(userOpenid, request.setMsgSeq(1));
client.c2c().sendStream(userOpenid, request.setStreamMsgId(first.getId())
        .setContentRaw("今天天气晴，适合出门。要不要一起走走？").setIndex(1)
        .finishWithSuggest("来段诗", "换个话题"));   // = input_state 20 + suggest_prompt
```

## R25 群机器人状态与权限变更事件（官方 2026-12-11 新增 4 个）

四个事件都复用 Intent `GROUP_AND_C2C_EVENT`（1<<25），**不需要额外订阅新位**；
官方 Intents 清单只列了 `GROUP_BOT_RECV_SCOPE_CHANGE`，另外三个只出现在事件页。

```java
// 【事件】机器人接收群消息范围变化：recv_msg_setting 变化前后值都在事件体里
client.bus().on(GroupBotRecvScopeChangeEvent.class).register(event -> log.info(
        "group={} {} → {} op={}", event.getGroupOpenid(), event.getPreviousRecvMsgSetting(),
        event.getRecvMsgSetting(), event.getOpMemberOpenid()));

// 【事件】群内是否允许机器人主动发消息变化
client.bus().on(GroupBotProactiveMsgChangeEvent.class).register(event -> log.info(
        "group={} allow={}（原 {}）", event.getGroupOpenid(),
        event.getAllowProactiveMsg(), event.getPreviousAllowProactiveMsg()));

// 【事件】机器人在群里的身份变化（owner/admin/member），附带变更后的管理员权限项
client.bus().on(GroupMemberRoleChangeEvent.class).register(event -> {
    log.info("group={} member={} {} → {}", event.getGroupOpenid(), event.getMemberOpenid(),
            event.getPreviousMemberRole(), event.getMemberRole());
    event.getAdminPermissions().forEach(p ->
            log.info("permission={} groupAuthorized={}", p.getPermission(), p.getGroupAuthorized()));
});

// 【事件】机器人管理员权限逐项开关变化
client.bus().on(GroupBotPermissionChangeEvent.class).register(event ->
        event.getChanges().forEach(c -> log.info("group={} permission={} enabled={}",
                event.getGroupOpenid(), c.getPermission(), c.getEnabled())));
```

迁移提示：`GROUP_MSG_RECEIVE` / `GROUP_MSG_REJECT` 两个事件官方已在 2026-12-18 **下线**，
合并进 `GROUP_BOT_RECV_SCOPE_CHANGE`。SDK 仍保留 `GroupMsgReceiveEvent` / `GroupMsgRejectEvent`
两个类（标了 `@Deprecated`）以兼容存量代码，新代码一律订阅 `GroupBotRecvScopeChangeEvent`。

## 常用配置项速记

| 想要的效果 | 配什么 |
| --- | --- |
| 提高并发出站 | `requestsPerSecond`（默认 20，本地令牌桶） |
| 事件线程不够用 | `eventThreads`（默认 4）+ `eventQueueCapacity`（默认 512，下限 16） |
| 慢审批不堵其它会话 | 拦截器加 `partitionByConversation()`，并把 `decisionTimeoutMs`（默认 2000）配足 |
| 重复推送去重 | `dedupeEnabled(true)` + `dedupeTtlMs` / `dedupeMaxEntries` |
| 重连节奏 | `reconnectBaseDelayMs`（默认 1000）/ `reconnectMaxDelayMs`（默认 60000）/ `reconnectSameErrorLimit`（默认 5） |
| HTTP 超时 | `connectTimeoutMs` 10000 / `readTimeoutMs` 15000 / `writeTimeoutMs` 15000 |
| 多分片 | `shard`（默认 `{0, 1}`）；先 `client.gatewayInfo().getGatewayBot()` 看平台建议的 `numShards` |
| 备机 | `QQBotDefinition.passive(true)` 或运行期 `bot.passive(true)` |

## 收尾三件事

1. 订阅登记写在 `client.start()` / `manager.startAll()` **之前**；
2. 退出走 `close()`（`QQBotClient`、`QQBot`、`QQBotManager` 都是 `AutoCloseable`），别只 `stop()` 就退出——`stop()` 只断网关，总线与线程池仍在；
3. 凭证从环境变量注入，日志里不要打 `appSecret`，也不要把它写进 `application.yml` 明文。
