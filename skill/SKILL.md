---
name: qqbot-sdk
description: 使用 qqbot-sdk（Maven cn.meilinkj.qqbot）进行 QQ 开放平台机器人 Java 开发：事件总线订阅（bus().on / onRaw / intercept / scope）、群聊@回复、单聊 C2C、频道与私信、富媒体图片视频语音文件、素材管理与 Markdown 引图、按钮互动回执、消息撤回与引用、群聊管理（群成员/黑名单/禁言/入群审批/自动审批策略/群公告与入群须知）、频道与子频道管理（增删改子频道/频道成员/身份组与权限/禁言/公告/精华/日程/音频/论坛帖子/接口授权）、自定义菜单与指令面板、单聊流式打字机消息与自动建议、错误码与重试白名单判定、多机器人实例（QQBotManager + QQBotConfigSource + passive 主备 + 运行期热更新 + 零实例启动后由界面动态添加）、功能插件热插拔（QQBotPlugin + QQBotScope）、网关生命周期与错误码判定、Spring Boot 3 接入（qqbot.shared + qqbot.bots.<实例名> 两级配置、@QQBotListener / @QQBotInterceptor / @QQBotLifecycle 注解）。当项目依赖 qqbot-sdk / QQBotClient / QQBotManager / QQBotEventBus，或用户要求开发 QQ 机器人功能、排查收不到消息与回复失败问题时使用。仅支持官方 api-v2 协议，禁止 OneBot / Simbot / NapCat 等非官方协议。
---

# qqbot-sdk：QQ 机器人 Java 开发

## Overview

qqbot-sdk 是严格对齐 QQ 机器人官方开发文档（api-v2）的 Java SDK：一个模块坐标覆盖群聊、单聊（C2C）、频道三类场景的消息收发，
以及群聊管理、频道管理（子频道、频道成员、身份组与权限、禁言、公告、精华、日程、音频、论坛帖子、接口授权）、表情表态、
自定义菜单与指令面板、素材管理、单聊流式输出等接口；2.0 另提供事件总线（顺序、拦截、分区串行、待决判定）、
多机器人实例与动态配置、功能插件热插拔三套运行时能力。本 Skill 给出真实签名、任务模板与平台规则，避免凭记忆臆造 API。

- **技能包版本**：`2.0.4`（对应 SDK `2.0.4` 的接口形态）
- 构件：`cn.meilinkj.qqbot:qqbot-sdk`（core 与 api 同一坐标，Java 17+），版本参考 Maven 仓库最新版本
- Spring Boot 3.x：`cn.meilinkj.qqbot:qqbot-sdk-spring-boot-starter`
- **JSON 层是 Jackson 3**：从 SDK 接过来的 `JsonNode`（`event.getRaw()`、`onRaw` 的 `d`、`JsonUtil.tree/mapper`）
  一律 import `tools.jackson.databind.*`，**不要写 `com.fasterxml.jackson.databind.*`**；Jackson 注解仍写
  `com.fasterxml.jackson.annotation.JsonProperty` 等旧包名（Jackson 3 复用 2.x 的 annotations，不换包名）。
- 主仓库：<https://gitee.com/meilinkj/qqbot-sdk>；详细文档：<https://gitee.com/meilinkj/qqbot-sdk/wikis>
- 官方协议文档（唯一依据）：<https://bot.q.qq.com/wiki/develop/api-v2/>

## 硬约束（生成代码必须遵守）

1. 只用本 Skill 或源码中真实存在的类与方法；不确定就先查 `references/api-reference.md`，禁止臆造签名；
2. 协议、字段、频控以官方 api-v2 文档为准，禁止生成 OneBot / Simbot / NapCat 等非官方协议代码；
3. appId/appSecret 一律从环境变量或配置中心注入，严禁硬编码进代码或写入 `application.yml` 明文；
4. 接口域名用 SDK 默认值 `https://api.bot.qq.com`（只有 `baseUrl` 一个开关，WSS 接入点由网关自己 `GET /gateway` 取），
   AccessToken 由 SDK 自动换取与刷新，不要手写换票逻辑；
5. SDK 用 SLF4J，宿主工程带 `logback-classic` 或 `slf4j-simple` 才有日志输出；
6. **订阅只走事件总线**：`client.bus().on(事件类).register(处理器)` / `client.bus().onRaw("事件名", 消费者)` /
   `client.bus().intercept(事件类).register(拦截器)`。没有把事件类和处理程序当两个参数传给 `client.on(...)` 的写法；
7. **接口与事件是两条线，不要混**：`client.group()/c2c()/channel()/bot()/groupManage()/channelManage()/menu()/panel()/
   interaction()/material()/gatewayInfo()/guildMember()/guildRole()/channelPermission()/guildSpeak()/announcement()/pin()/
   reaction()/schedule()/channelAudio()/thread()/apiPermission()` 上的方法是**接口**（主动 HTTP 调用，有频控与权限前提）；
   `bus().on(XxxEvent.class)` / `onRaw("事件名")` 收的是**事件**（平台按「事件名 + intents」通过网关推送，无频控概念）。
   `Intents.MESSAGE_AUDIT`、`GROUP_AND_C2C_EVENT` 是 **Intent 名**，不能当事件名写进 `onRaw`；
   事件名是大写下划线形式，如 `GROUP_AT_MESSAGE_CREATE`、`MESSAGE_AUDIT_PASS`。
8. **实例清单只有一个真相**：挂了 `QQBotConfigSource` 之后，手工 `manager.add/update/remove` 的改动会在下一次
   推送时被配置源覆盖（SDK 打 WARN）。做「界面动态添加机器人」时二选一：要么不挂配置源、直接手工管理实例，
   要么让配置源做唯一来源（数据库源写库后推送全量定义，或 `InMemoryQQBotConfigSource.put(...)`），不要混用。

## 最小骨架（所有功能都从这里起步）

```xml
<dependency>
    <groupId>cn.meilinkj.qqbot</groupId>
    <artifactId>qqbot-sdk</artifactId>
    <!-- 版本参考 Maven 仓库最新版本 -->
</dependency>
```

```java
import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.gateway.Intents;

QQBotConfig config = QQBotConfig.builder(
                System.getenv("QQBOT_APP_ID"), System.getenv("QQBOT_APP_SECRET"))
        .intents(Intents.of(Intents.GROUP_AND_C2C_EVENT))
        .build();

try (QQBotClient client = new QQBotClient(config)) {
    client.bus().on(GroupAtMessageCreateEvent.class)          // 【事件】登记要写在 start() 之前
            .register(event -> client.group()                 // 【接口】被动回复：msg_id 取事件的 d.id
                    .replyText(event.getGroupOpenid(), event.getId(), "回声: " + event.getContent()));
    client.start();                                           // 鉴权、心跳、断线重连、会话恢复全自动
    Thread.currentThread().join();
}
```

## 运行时模型速览

| 概念 | 入口 | 作用 |
|---|---|---|
| 单机直连 | `QQBotClient`（`AutoCloseable`） | 一台机器人：拿 API 客户端、事件总线、网关 |
| 事件总线 | `client.bus()` → `QQBotEventBus` | 订阅、拦截、去重、句柄、统计、诊断（`describe()`） |
| 分发顺序 | 去重（0 号拦截器）→ 拦截器链 → 处理器 → 原始监听 | 被拦下后，后两级都收不到这条事件 |
| 实例 | `QQBot`（`client()` / `bus()` / `plugins()` / `status()` / `passive()`） | 一台可启停、可切主备的机器人 |
| 管理器 | `QQBotManager` + `QQBotConfigSource` | 多实例的增删改与热更新，`sync()` 返回 `Diff`；不挂源也能零实例起步、界面里动态添加 |
| 插件 | `QQBotPlugin.bind(QQBotScope)` + `bot.plugins()` | 按功能整体装卸订阅与拦截规则 |
| Spring | `QQBotManager` Bean + `@QQBotListener` / `@QQBotInterceptor` / `@QQBotLifecycle` | 注解式装配，一个 Bean 合成一个插件 |
| 生命周期 | `client.onGatewayLifecycle(...)` / `GatewayLifecycleEvent.*` | 连接就绪、重连计划、不可恢复停连、关闭 |

## 任务导航

模板编号与 `references/recipes.md` 一一对应（R0~R25），签名与频控查 `references/api-reference.md`：

| 用户想做的事 | 用哪个模板 | 关键入口 |
|---|---|---|
| 第一个能跑的机器人 | R0 | `QQBotConfig.builder` → `new QQBotClient(config)` → `bus().on(...)` → `start()` |
| 群聊被@后回复、主动推公告、挂按钮 | R1 | `bus().on(GroupAtMessageCreateEvent.class)`；`group().replyText / sendText / sendMessage` |
| 私聊问答、输入中提示、唤醒消息、拿群消息 msg_id 私聊回复 | R2 | `bus().on(C2CMessageCreateEvent.class)`；`c2c().replyText / sendInputNotify / sendWakeupText / getUserInfo` |
| 发图片/视频/语音/文件 | R3 | `group().sendImageByUrl / uploadMedia / uploadBinary / uploadChunked / uploadFile` → `MessageRequest.media(fileInfo)` |
| Markdown、官方模板、图文卡片、素材引图、Markdown 被动回复 | R4 | `group().replyMarkdown / replyMarkdownAt / replyMarkdownWithReference / replyMarkdownWithKeyboard`、`MessageMarkdown.ofContent` / `setTemplateId+setParams`、`material().uploadImage` + `markdownImage` |
| 按钮点击回执 | R5 | `bus().on(InteractionCreateEvent.class)` → `interaction().respondSuccess(id)` |
| 频道发言、私信、频道侧直传图片 | R6 | `bus().on(ChannelMessageEvent.class)`；`channel().sendMessage / createDms / sendDms / sendImageFile` |
| 撤回、引用回复、用 event_id 回复 | R7 | `group().recall / c2c().recall / channel().recall`；`V2MessageReference.of`；`setEventId` |
| 不阻塞事件线程、并发批量发送 | R8 | 只有 api-reference 标了 `+async` 的方法有 `CompletableFuture xxxAsync` |
| Spring Boot 3 接入 | R9 | `qqbot.shared.*` + `qqbot.bots.<实例名>.*`；注入 `QQBotManager`，客户端走 `manager.get("main").client()` |
| 注解式订阅 / 拦截 / 生命周期 | R10 | `@QQBotListener`、`@QQBotInterceptor`（返回 `Decision`）、`@QQBotLifecycle` + `GatewayLifecycleEvent.*` |
| 错误分类、审核分流、限流处理 | R11 | `ApiException.isRateLimited()/isRetryable()/isPendingAudit()`、`QQBotAuthException.isFatal()`、`WsCloseCode` |
| 撤回失败分情况处理 | R7 | `ApiException.isRecalledByOtherMember()/isAlreadyRecalledByBot()/isRecallWindowExceeded()` |
| 官方未建模事件兜底 | R12 | `bus().onRaw("事件名", d -> ...)`、`bus().on(GenericEvent.class, e -> e.getRaw())` |
| 群信息/成员/黑名单/禁言/入群审批/群公告 | R13 | `client.groupManage()`（群信息、群公告等接口仅白名单开放，未开通 `11253`） |
| 群成员进出事件、入群申请自动审批策略 | R14 | `Intents.GROUP_MEMBER_EVENT`；`GroupJoinRequestEvent` → `approveJoinRequest`；`JoinApprovalStrategy*` |
| 单聊流式（打字机）输出 | R15 | `c2c().sendStream`，首片不带 `stream_msg_id`、结束 `finish()` 置 `input_state=10` |
| 单聊回复下挂自动建议按钮 | R24 | `MessageRequest.suggestPrompt(...)`、`StreamMessageRequest.finishWithSuggest(...)`（仅单聊，≤3 条） |
| 聊天窗口菜单 / 指令面板 | R16 | `menu().setMenu(Menu.of(...))`、`panel().createPanel / updatePanelTarget` |
| 建分组、增删改子频道 | R17 | `client.channelManage()`（需频道管理员权限） |
| 频道全员/指定/批量禁言、消息频率 | R18 | `client.guildSpeak()`；`mute_seconds` 是字符串秒，解除传 `GuildMuteRequest.UNMUTE` |
| 频道成员、身份组、子频道权限 | R19 | `guildMember()` / `guildRole()` / `channelPermission()`（权限为十进制位掩码字符串） |
| 多台机器人、运行期改配置、主备切换 | R20 | `QQBotManager` + `InMemoryQQBotConfigSource`（或自定义 `QQBotConfigSource`）+ `passive` |
| 启动时不带任何机器人、界面里动态添加 | R9 末段 | `qqbot.bots` 留空 → `manager.add/update/remove`；或提供自定义 `QQBotConfigSource` Bean |
| 把功能做成可装卸的插件 | R21 | `QQBotPlugin` 的 `id/order/required/bind/onEnable/onDisable` |
| 顺序、分区串行、待决、句柄、统计 | R22 | `order / partitionByConversation / partitionKey / failClosed / DecisionHandle / QQBotHandle / stats` |
| 公告、精华、表态、日程、音频、帖子、授权链接 | R23 | `announcement() / pin() / reaction() / schedule() / channelAudio() / thread() / apiPermission()` |
| 机器人自身信息、频道列表、分享链接 | R23 末段 | `client.bot().getBot / getGuilds / getGroupBotState / generateShareLink` |
| 机器人群身份/权限/接收范围变更事件 | R25 | `GroupBotRecvScopeChangeEvent`、`GroupBotProactiveMsgChangeEvent`、`GroupMemberRoleChangeEvent`、`GroupBotPermissionChangeEvent`（仍走 `GROUP_AND_C2C_EVENT`） |

## 关键平台规则速记（写代码前先对照）

### 接口侧（你主动调用：频控、窗口、权限）

| 规则 | 数值 |
|---|---|
| 群聊被动回复 | msg_id **60 分钟**内有效（2026-11-17 起，原 5 分钟），同一 msg_id 最多 5 次、机器人开发者是该群群主或管理员时放宽到 **50 次**，msg_seq 递增（`replyText` / `replyMarkdown*` 自动处理） |
| Markdown 被动回复 | `msg_id` / `msg_seq` 是请求体顶层字段，**与 `msg_type` 无关**：Markdown（msg_type=2）同样算被动回复、不占主动额度（官方「Markdown + 键盘」示例即带这两个字段）。单聊、群聊自定义 Markdown 自 **2026-04-23** 起对所有机器人开放，**无需申请模板**；频道仍需内邀。传 markdown 后顶层 `content` 必须为空（`22006` / `304061`） |
| 群消息私聊回复 | 群消息的 msg_id 直接传给 `client.c2c().replyText(发送者 user_openid, 群消息 d.id, 文本)`（2026-11-17 起），要求互为好友；时效与次数按群规则算，且**与群内回复共用上限** |
| 单聊被动回复 | msg_id 60 分钟内有效，最多 4 次 |
| 撤回时限 | 发送后 2 分钟内；管理员机器人可撤回群成员消息。撤回失败自 **2026-11-27** 起按错误码区分：`40064009` 被**其他成员**撤回、`40064010` 被**本机器人**撤回过不可重复、`40064004` 超时、`40062003` 无权限、`40061001` 参数无效、`50065001` 可重试 |
| 群/单聊发消息 | 平台侧 100 QPS；撤回 10 QPS；素材上传 50 QPS；互动回执 50 QPS |
| 频道发言 | 每子频道 5 条/秒；频道被动回复不需要 msg_seq |
| 富媒体 | `file_type` 1=图片 2=视频 3=语音 4=文件；二进制直传 ≤5MB，超过走分片 |
| `msg_type` | 0=文本、2=Markdown、6=输入中（单聊 `input_notify`）、7=富媒体、8=图文卡片 |
| 群信息/群成员/群公告/群内状态 | 白名单开放，未开通报 `err_code=11253`；群信息、群公告列表、`bot_state` 官方页面均为 **30 QPS**（变更记录 2026-12-11 把 30 次/分上调为 30 次/秒） |
| 群管理批量上限 | 移除/黑名单/禁言单次 ≤20 人；自动审批策略 ≤20 个；白名单号码单次 ≤10000；群公告单页 ≤50 |
| HTTP 重试白名单 | 官方 2026-12-18「错误处理与重试策略」：只有服务端内部错误 `50000000~59999999` 指数退避重试、`40011027` 换新 access_token 后重试；**429 及其余 err_code 一律不自动重试**（无限重试会被平台暂停该接口能力）；重试消息接口必须复用同一 `msg_id`+`msg_seq` |
| 流式消息 | 仅单聊 `POST /v2/users/{openid}/stream_messages`，50 QPS；`input_state` 1=生成中、10=结束、11=自动建议生成中、20=消息发送完成；改已下发前缀要用 replace 否则 40007；频控超限 50002 |
| 自动建议 `suggest_prompt` | 官方 2026-12-18 新增，**只有单聊** messages（文本/Markdown）与 stream_messages 支持；请求体顶层数组、元素只有 `text`；一条消息 ≤3 条、每条 ≤20 个汉字；流式只能在 `input_state=20` 的收尾片携带，且带建议时正文发完不能再发 10 |
| 素材管理 | prepare → PUT 直传 → complete 换 `qqbot-media://` 引用；单机器人默认 100 张，超限 40035007；删除后引用立即失效 |
| 自定义菜单 | GET 30 QPM / PUT 5 QPM（全量覆盖），仅单聊生效；一级 ≤10 项、名称 ≤10 字符（中文算 2）、二级 ≤5 项、链接必须 https |
| 指令面板 | 列表/详情 30 QPM，创建/修改/删除 10 QPM，关联对象 60 QPM；机器人最多 20 个面板、关联对象单次 ≤20 |
| 频道管理 | 频道与子频道 6 端点均 50 QPS，需管理员权限 |
| 频道管理系 | 精华 ≤20/子频道；接口授权链接默认每频道 3 条/天；频道成员列表与论坛帖子仅私域机器人、音频仅音频类机器人、表态仅频道场景；**频道级公告的创建/删除官方 2026-12-18 起标注已下线**（`announcement()` 已 `@Deprecated`），群公告查询走 `groupManage().getAnnounces`；**频道日程 5 接口官方 2026-12-23 起全部标注已下线**（`schedule()` 已 `@Deprecated`，无替代接口；原频控「日程创建 10 次/天·管理员、100 次/天·频道」仅作历史资料） |
| 客户端全局限流 | SDK 侧默认 20 QPS，`requestsPerSecond(n)` 可调（本地令牌桶，独立于平台频控） |

### 事件侧（平台推送：靠 Intent 订阅，无频控概念）

| 规则 | 说明 |
|---|---|
| 群聊收消息 | 被 @ 推 `GROUP_AT_MESSAGE_CREATE`；平台开启「接收所有消息」后每条群消息推 `GROUP_MESSAGE_CREATE`（事件类是父子关系，取字段方式相同） |
| 群成员进出、入群申请 | Intent `GROUP_MEMBER_EVENT`(1<<24)，需平台开通；`GROUP_JOIN_REQUEST` 仅机器人为该群管理员时可收 |
| 群机器人状态与权限 | 2026-12-11 新增 `GROUP_BOT_RECV_SCOPE_CHANGE` / `GROUP_BOT_PROACTIVE_MSG_CHANGE` / `GROUP_MEMBER_ROLE_CHANGE` / `GROUP_BOT_PERMISSION_CHANGE` 四个事件，**复用 `GROUP_AND_C2C_EVENT`(1<<25)，不用额外订阅 Intent 位**；`GROUP_MSG_RECEIVE` / `GROUP_MSG_REJECT` 官方已于 2026-12-18 下线并合并进 `GROUP_BOT_RECV_SCOPE_CHANGE`（SDK 保留两个事件类但标 `@Deprecated`） |
| 消息审核 | Intent 是 `MESSAGE_AUDIT`(1<<27)，事件名只有 `MESSAGE_AUDIT_PASS` / `MESSAGE_AUDIT_REJECT`，SDK 都投递成 `MessageAuditedEvent`，用 `isPass()` 分流 |
| 频道消息 | `AT_MESSAGE_CREATE` / `MESSAGE_CREATE` / `DIRECT_MESSAGE_CREATE` 统一投递成 `ChannelMessageEvent`，字段走 `getMessage()` |
| 官方无字段规格的事件 | `GUILD_MEMBER_*`(3)、`MESSAGE_REACTION_*`(2)、`FORUM_*`(8)、`AUDIO_*`(4) 共 17 个 → 投递成 `GenericEvent`，只能 `getRaw()` 自己取，**不要凭记忆写取值字段** |
| 无位移值的意图 | `OPEN_FORUM_*`、`AUDIO_OR_LIVE_CHANNEL_MEMBER_*` 官方未公布 Intent 位，需按平台授予的原始掩码配 `intents` |
| 事件外层 ID 与接口衔接 | `getEventId()` 是 Payload 外层 `id`（被动回复的 `event_id`）；消息体里的 `id` 是 `msg_id`，两者用途不同 |
| 菜单开关 / 面板指令 | **不产生 `INTERACTION_CREATE`**：开关切换后消息 ext 带 `<switch_id>=1`，面板 command 只把名称填进输入框；只有消息内 Keyboard 按钮需要回执 |
| 事件自带实例 | 多台机器人时回复一律写 `event.bot().client()...`，不要用外层变量里的 client，避免串凭证 |

## 新手排查顺序（收不到 / 回不了消息）

1. 开放平台**沙箱配置**里加没加测试号、测试群（最高频原因）；
2. `intents` 有没有订阅到位：群+单聊 `GROUP_AND_C2C_EVENT`、群成员 `GROUP_MEMBER_EVENT`、按钮 `INTERACTION`、
   审核 `MESSAGE_AUDIT`、频道 `GUILD_MESSAGES` / `PUBLIC_GUILD_MESSAGES`；启动前可用
   `EventType.GROUP_AT_MESSAGE_CREATE.getIntent()` 自检；
3. 日志里有没有 READY（没有=没连上网关，查凭证与网络）；`client.bus().describe()` 看订阅登记是否真的挂上；
4. 回复报 401 不用管（SDK 自动刷新 token 重试）；报 429 **不会自动重试**（官方禁止对频控重试），要降发送频率或改走被动回复；
5. 被踢下线看关闭码：4013/4014（意图问题）、4006/4007（会话/序号非法）、4010~4012（分片与版本）属配置类，
   SDK 不会靠重连自愈，需改配置；4914/4915（下架/封禁）直接停连；4008/4009 SDK 自动 RESUME。
   判定接口：`WsCloseCode.canResume / canIdentify / isConfigFatal / isFatal`；
6. 换票失败带业务码（如 10004 机器人不存在、11251 appid 错误）属凭证永久错误：SDK 停连并回调
   `onFatal`（或投递 `GatewayLifecycleEvent.Fatal`），改好 appId/appSecret 后要显式 `client.start()` /
   `bot.start()` 才会重连——`QQBotStatus.FATAL` 与 `STOPPED` 都不会自动恢复；
7. 群里只有 @ 机器人才推 `GROUP_AT_MESSAGE_CREATE`；要每条群消息需平台开启「接收所有消息」。

## Resources

- `references/api-reference.md`：22 个 API 类与全部公开方法签名（含官方 path、频控、`+async` 标注）、
  请求体工厂与字段、事件名 ↔ intent ↔ 事件类对照表、Intents 位值、`QQBotConfig` 全参数默认值、
  异常与关闭码分类、多实例运行时、Starter 两级配置键与注解属性
- `references/recipes.md`：R0~R25 任务模板，每段代码都用 2.0 的真实签名，标注【事件】/【接口】归属
