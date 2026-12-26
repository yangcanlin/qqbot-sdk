# Changelog

> 最后修改时间：2026-12-27 02:48:56

本文件记录 SDK 的版本变更。格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## [2.0.4] - 2026-12-27

> **已发布到 Maven Central**（`cn.meilinkj.qqbot`：`qqbot-sdk` 与 `qqbot-sdk-spring-boot-starter`，含 sources / javadoc / GPG 签名；
> `qqbot-sdk-example` 不发布）。repo1 实测 19 个文件全部可见，主 jar md5 `38237328ffc3866311e9ea74953a57f3` 与本地构建一致，
> metadata `latest` / `release` 均已指向 `2.0.4`。
>
> 对齐官方
> [`api-v2` 更新记录 20261223 / 20261225](https://bot.q.qq.com/wiki/develop/api-v2/changelog.html)。
> 本版本无行为变更，全部为废弃标注与注释措辞对齐，可从 `2.0.3` 直接升级。

### 变更

- **频道日程接口整体标 `@Deprecated`**：官方 2026-12-23 起把日程 5 个接口页面
  （获取日程列表 / 获取日程详情 / 创建日程 / 修改日程 / 删除日程）标题全部改为「××【已下线】」，
  注意框原话：「该接口已下线，以下接口说明仅作历史资料保留，不再适用于当前的接入与调用。」
  SDK 相应给 [`ScheduleApi`](qqbot-sdk/src/main/java/cn/meilinkj/qqbot/api/ScheduleApi.java) 与
  [`QQBotClient#schedule()`](qqbot-sdk/src/main/java/cn/meilinkj/qqbot/api/QQBotClient.java) 打上 `@Deprecated`，
  方法签名保留可编译（口径与 2.0.3 的 `AnnouncementApi` 一致）。
  官方日程对象模型页（schedule/model.html）**未下线**，故响应模型 `Schedule` 不标废弃；
  请求模型 `ScheduleRequest` 沿用公告批次先例（`GuildAnnouncementRequest` 未标）同样不标。
  官方未给出日程的替代接口；EventType / Intents 中本就没有日程事件，事件侧不受影响。
- **11253 注释措辞对齐**：官方 2026-12-25「优化错误码描述」把公共错误码 11253 从
  「ErrorCheckAppPrivilegeNotPass 检查应用权限不通过，该机器人应用未获得调用该接口的权限，需要向平台申请」
  精简为「ErrorCheckAppPrivilegeNotPass **应用无接口访问权限**」（`openapi/error/error.html` 与
  `dev-prepare/api-call-guide.html` 两页逐字比对，除此行外无其他差异）。
  `AccessTokenManager` 的 FATAL 清单注释改用新措辞；SDK 的重试判定逻辑不受影响——11253 本就在永久错误码清单内。

## [2.0.3] - 2026-12-20

> **已发布到 Maven Central**（`cn.meilinkj.qqbot`：`qqbot-sdk` 与 `qqbot-sdk-spring-boot-starter`，含 sources / javadoc / GPG 签名；
> `qqbot-sdk-example` 不发布）。全新工程从中央仓库解析实测得到 `qqbot-sdk-spring-boot-starter:2.0.3` → `qqbot-sdk:2.0.3` →
> `tools.jackson.core:jackson-databind:3.1.9` → `com.fasterxml.jackson.core:jackson-annotations:2.21` +
> `tools.jackson.core:jackson-core:3.1.9`，不带 Jackson 2 databind。
> 发行版附件见 <https://gitee.com/meilinkj/qqbot-sdk/releases/tag/v2.0.3>。
>
> ⚠️ 上一轮为验证 issue 临时打的 `2.0.2-il2aiz` 预发布 tag 与发行版**已取消删除**，该版本从未进入中央仓库，请统一改用 `2.0.3`。
>
> 本版本包含两批改动：① 回应 Gitee issue
> [`IL2AIZ`](https://gitee.com/meilinkj/qqbot-sdk/issues/IL2AIZ)，补齐群聊与单聊的 Markdown 被动回复便捷方法；
> ② 对齐官方
> [`api-v2` 更新记录 20261211 / 20261218](https://bot.q.qq.com/wiki/develop/api-v2/changelog.html)
> 的群公告、群信息群主、`bot_state` 管理员权限、4 个群机器人状态事件、单聊自动建议、频道公告下线与「错误处理与重试策略」。
> 全量 `mvn -o clean test` **224 项通过**（qqbot-sdk 198 + spring-boot-starter 26，0 失败 0 跳过）。

### 新增

- **`GroupApi` 群聊 Markdown 被动回复 5 个方法**：
  `replyMarkdown(groupOpenid, msgId, markdown)`（正文原样）、
  `replyMarkdown(groupOpenid, msgId, MessageMarkdown)`（模板参数与 `force_verify_image_resource` 完整控制）、
  `replyMarkdownAt(groupOpenid, msgId, markdown, memberOpenid)`（正文前置 `InlineContent.atUser`，
  第 4 个参数必须是 `member_openid`）、
  `replyMarkdownWithReference(groupOpenid, msgId, markdown, refMsgIdx)`（`message_reference` 引用气泡）、
  `replyMarkdownWithKeyboard(groupOpenid, msgId, markdown, keyboard)`（内嵌键盘）。
  `msg_seq` 仍由 `MsgSeqAllocator` 按 `msg_id` 自动递增，与 `replyText` 共用同一份序号表。
- **`C2CApi` 单聊侧对称能力**：`replyMarkdown`（两个重载）+ `replyMarkdownWithReference` +
  `replyMarkdownWithKeyboard`。单聊被动回复窗口是 60 分钟、同一 `msg_id` 最多 **4** 次（群聊 5/50 次）。
  单聊便捷方法不含 `@人` 重载——一对一会话里 @ 没有意义。
- 测试：`ApiPathTest` 新增 `groupReplyMarkdownVariants`、
  `groupReplyMarkdownWithKeyboardSharesAllocatorWithReplyText`、`c2cReplyMarkdownVariants`，
  断言 `msg_type=2`、顶层 `content` 不出现、`msg_seq` 与 `replyText` 连续递增、
  `message_reference.message_id` 与 `keyboard.id` 落位。

### 依据（官方口径，逐条核对）

- [`发送群聊消息`](https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages.post.html)
  的「Markdown + 键盘消息（msg_type=2）」请求示例本身就带 `msg_id` + `msg_seq`：
  `msg_id` / `msg_seq` / `event_id` / `message_reference` 都是**请求体顶层字段，与 `msg_type` 无关**，
  所以 Markdown 消息是合法的**被动回复**，走 60 分钟 / 5 次（群主或管理员 50 次）窗口，
  **不消耗主动消息额度**。单聊侧 [`发送单聊消息`](https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_messages.post.html)
  的「Markdown 消息（msg_type=2）」示例同理。
- [`Markdown 消息`](https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/type/markdown.html)
  2026-04-23 能力更新：单聊、群聊自定义 Markdown 已对所有机器人开放，**无需申请 Markdown 模板**
  （频道场景仍需内邀）。
- 官方富媒体与图文卡片示例展示了 `msg_id` 与 `message_reference` **同时携带**，因此引用气泡可叠加在被动回复上；
  引用索引来自事件 `message_scene.ext` 的 `msg_idx`，机器人自己的消息来自响应 `ext_info.ref_idx`。
- 边界提醒（写进 javadoc）：传 markdown 后顶层 `content` 必须为空（`22006` / `304061`）；
  **群消息不支持流式参数**，打字机效果只有单聊 `/stream_messages`；
  `template_id` / `custom_template_id` 官方已标废弃，模板类失败码为 `304036` / `40034127`。

### 澄清（issue 里的两个问题）

- 「`markdown + atUser` 但不带 `msg_id`」按官方定义属于**主动消息**（区分主动/被动只看有没有带
  `msg_id` / `event_id`）：消耗主动额度（企业认证 Bot 维度 60/qpm、未认证 30/qpm；单关系 20/qpm；
  每群每天 1000 条），且用户关闭「允许主动发送」后一律失败（`40034105` 等），也不会挂在被 @ 的消息下面。
  作为超窗兜底可用，不该当回复主路径。
- `InlineContent.atUser(id)` 在群聊 Markdown 里填 `member_openid`，填 `user_openid` @ 不到人。

### 新增（对齐官方 20261211 群公告 / 群信息 / bot_state / 事件）

- **群公告列表 `GroupManageApi#getAnnounces(groupOpenid, cursor, limit)`**：官方
  `GET /v2/groups/{group_openid}/announces`（30 QPS，白名单开放，未开通 `11253`），返回
  `Page<GroupAnnouncement>`。新模型 `api/response/GroupAnnouncement` 逐字段对齐官方响应体：
  `content` / `publishTime` / `pinned` / `publisherOpenid` / `publisherName` / `readCount` / `images[]` /
  `type`（只有 `announcement` 与 `instruction`）。`limit` 默认 10、最大 50，SDK 侧直接校验区间；
  游标翻页沿用 `Paging.page()`，官方 `next_cursor` 为空串即「没有更多」。
- **`GroupInfo` 群主字段**：官方 2026-12-11 起群基本信息新增 `owner_openid` / `owner_union_openid`，
  补 `getOwnerOpenid()` / `getOwnerUnionOpenid()`。
- **`GroupBotState` 管理员权限项**：官方 2026-12-11 起 `bot_state` 新增 `admin_permissions[]`，
  元素为 `core/model/BotPermissionItem{permission, groupAuthorized}`；`permission` 官方列举
  `remove_member` / `recall_others_message` / `at_all_members`。模型放 `core/model` 是因为
  `GroupMemberRoleChangeEvent`（事件侧）也复用它，而 `core/event` 不允许 import `api.*`。
- **4 个群机器人状态变更事件**（均复用 `Intents.GROUP_AND_C2C_EVENT`，无需新增 Intent 位）：
  `GroupBotRecvScopeChangeEvent`（`GROUP_BOT_RECV_SCOPE_CHANGE`，接收消息范围变更，
  含 `recvMsgSetting` / `previousRecvMsgSetting`）、
  `GroupBotProactiveMsgChangeEvent`（`GROUP_BOT_PROACTIVE_MSG_CHANGE`，允许主动消息开关变更）、
  `GroupMemberRoleChangeEvent`（`GROUP_MEMBER_ROLE_CHANGE`，群身份变更，含变更后 `adminPermissions`）、
  `GroupBotPermissionChangeEvent`（`GROUP_BOT_PERMISSION_CHANGE`，管理员权限逐项开关变更，
  `changes[]BotPermissionChangeItem{permission, enabled}`）。`EventType` 注册到 62 个事件名。
- **单聊自动建议 `suggest_prompt`**（官方 2026-12-18）：新增 `api/request/SuggestPrompt`
  （官方结构只有 `text` 一个字段），`MessageRequest` 与 `StreamMessageRequest` 都挂
  `@JsonProperty("suggest_prompt") List<SuggestPrompt>`，setter 走同一个 `SuggestPrompt.check()`
  校验「单条消息 ≤3 条、文本非空」；便捷入口 `MessageRequest.suggestPrompt(String...)` 与
  `StreamMessageRequest.finishWithSuggest(String...)`，两者空参口径一致：只清字段（`suggest_prompt`
  不序列化），不会发出空数组。
- 测试：`GroupManageApiTest.groupAnnounceList` / `groupInfoOwnerFields`、
  `ApiPathTest.botGroupStateAndShareLink`（`admin_permissions` 三项）、
  `QQBotEventBusTest.groupBotStateAndPermissionEventsParseOfficialPayloads`（4 个事件的官方示例载荷逐字段，
  含嵌套 `admin_permissions` 与 `changes`）、`RequestSerializationTest` 新增 2 例
  （`suggest_prompt` 顶层落位与 ≤3 条/非空校验、`input_state` 11/20 与 `finishWithSuggest` 含空参不发空数组）。

### 变更（对齐官方 20261218 重试策略与接口下线）

- **`HttpApiClient` 重试判据改为官方白名单**：只重试服务端内部错误 `50000000~59999999`（指数退避 + 随机抖动 +
  总次数上限）与 `40011027`（先重新获取 access_token 再重试），其余 err_code 一律立即抛出。
  **`429` 频控不再自动重试**——官方新章节明确「对于开发者无限重试等异常调用，平台将会对该机器人暂停使用该接口能力的处理」。
  401 状态码仍走刷新 token 重试（官方另一条既有规则）。重试沿用同一份请求体，天然满足官方
  「消息类接口重发必须复用同一 `msg_id` + `msg_seq`」的幂等要求。
- **`ApiException` 新增判定**：`isServerError()`（`50000000~59999999`）、`isTokenInvalid()`（`40011027`）、
  `isRetryable()`（前两者之和），并把 `isRateLimited()` 的 javadoc 改写为「官方不再列入可重试白名单」。
- **`GROUP_MSG_RECEIVE` / `GROUP_MSG_REJECT` 事件下线**：官方 2026-12-18 起把这两个事件合并进
  `GROUP_BOT_RECV_SCOPE_CHANGE`，并从 Intents 清单里删掉这两行。按「保留兼容 + 标废弃」处理：
  `GroupMsgReceiveEvent` / `GroupMsgRejectEvent` 类与 `EventType` 枚举项都加 `@Deprecated` 并在 javadoc 里
  指向替代事件，不做删除，存量订阅代码仍可编译。
- **频道级公告接口下线**：官方把「创建频道公告」「删除频道公告」两页标题改为【已下线】并说明
  「仅作历史资料保留，不再适用于当前的接入与调用」。`AnnouncementApi` 与 `QQBotClient#announcement()`
  标 `@Deprecated`，javadoc 指向群公告 `GroupManageApi#getAnnounces`。子频道级公告官方更早就标废弃，SDK 从未封装，不受影响。
- **群信息 / 群公告 / `bot_state` 三处频控 javadoc 由 30 QPM 改为 30 QPS**（对齐官方页面与变更记录）；
  同批核实的 `members`(60 QPM)、`member_blacklist`(30 QPM)、`join_request_list`(30 QPM) 官方仍是 QPM，未改动。
- **`StreamMessageRequest.setInputState` 取值放开到 1 / 10 / 11 / 20**：官方 2026-12-18 给 `input_state`
  新增了 11（自动建议生成中）与 20（消息发送完成），此前只允许 1/10 会让新状态无法构造。

### 依据（官方原文，逐字核对）

- 群公告：`cursor` 首页传空、`limit` 默认 10 最大 50；返回按时间倒序，**入群须知仅在首页出现且排在最前**；
  `next_cursor` 为空表示没有更多；错误码只有 `11253`。
- `suggest_prompt` 是**请求体顶层字段**、类型 `[]SuggestPrompt` 而非字符串数组；官方原话
  「一个消息最多3个自动建议，每条建议最多为20个汉字，不能为空」；**官方发送群聊消息页没有这个字段**，
  所以只挂在单聊 `messages` 与 `stream_messages` 上。
- 流式自动建议：官方原话「注意:只有在状态为20的消息中携带此字段.」
  「如果需要发送自动建议,则发送完正文后,不能发送状态10.」——`finishWithSuggest()` 即按这条规则把收尾片置为 20。
- 被动回复 `event_id` 官方现值：群聊 `INTERACTION_CREATE` / `GROUP_ADD_ROBOT` / `GROUP_BOT_RECV_SCOPE_CHANGE`，
  单聊 `INTERACTION_CREATE` / `C2C_MSG_RECEIVE` / `FRIEND_ADD`，已写进 `MessageRequest#eventId` 的 javadoc。
- 重试策略：可重试仅 `50000000~59999999`（退避 1s、2s、4s… + 随机抖动 + 总次数上限）与 `40011027`（换凭证后重试），
  见 [错误处理与重试策略](https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/api-call-guide.html)。

### 存疑（官方没写，SDK 不硬编码）

- `suggest_prompt` 超限/为空的官方错误码未公布，因此只做客户端校验（`IllegalArgumentException`），不映射 err_code；
  每条 20 汉字的长度算法（是否按中文=2 计）官方未给口径，SDK 不校验长度。
- `admin_permissions` 变更记录说「固定 3 项」，但接口页未声明数组长度与顺序，SDK 按可变列表解析。
- 官方 Intents 清单只列了 `GROUP_BOT_RECV_SCOPE_CHANGE`，另外 3 个新事件只在事件页出现；
  SDK 按事件页把它们统一归到 `GROUP_AND_C2C_EVENT`(1<<25)，并在 `Intents` javadoc 里写明这一出入。
- 4 个新事件字段官方未标必填/可空，SDK 全部用包装类型（`Long` / `Boolean`）接收，缺失即 `null`。

## [2.0.2] - 2026-12-07

> **已发布到 Maven Central**（`cn.meilinkj.qqbot`：`qqbot-sdk` 与 `qqbot-sdk-spring-boot-starter`，含 sources / javadoc / GPG 签名；
> `qqbot-sdk-example` 不发布）。全新工程从中央仓库解析实测得到 `tools.jackson.core:jackson-databind:3.1.9` →
> `com.fasterxml.jackson.core:jackson-annotations:2.21` + `tools.jackson.core:jackson-core:3.1.9`，不带 Jackson 2 databind。
> 发行版附件见 <https://gitee.com/meilinkj/qqbot-sdk/releases/tag/v2.0.2>。
>
> JSON 层从 Jackson 2 升级到 **Jackson 3（`tools.jackson`）**，并补齐官方
> [`api-v2` 更新记录 20261127](https://bot.q.qq.com/wiki/develop/api-v2/changelog.html) 的群消息撤回错误码。
> Jackson 3 改变了公开 API 上 Jackson 类型的身份：直接接收 `JsonNode` / `ObjectMapper` 的业务代码需要改 import，
> 只调 `client.group().sendText(...)` 这类 POJO 接口的代码不受影响——升级前请先读下面「编译期不兼容变更」一节。
> 全量 `mvn clean test` **214 项通过**（qqbot-sdk 188 + spring-boot-starter 26，0 失败 0 跳过）。

### 编译期不兼容变更（Jackson 3）

- **JSON 层换到 Jackson 3**：`com.fasterxml.jackson.core:jackson-databind` 2.17.2 → `tools.jackson.core:jackson-databind`
  **3.1.9**。取 3.1 线而非最新 GA 的理由：官方迁移指南明确 3.0 是 transitional、**3.1.x 是 3.x 线首个 LTS（约 2 年支持）**，
  且 Spring Boot 4.0 / 4.1 / 4.2 管理的 `jackson-bom` 正是同线的 3.1.8。父 pom 改用 `tools.jackson:jackson-bom` 统一管版本，
  并移除 `jackson-datatype-jsr310`（无任何模块引用，且 Jackson 3 已把 jsr310 / jdk8 / parameter-names 内置进 databind，无需再注册模块）。
  - **注解一个都不用改**：Jackson 3 继续复用 Jackson 2 的 `jackson-annotations`（3.1.9 的 BOM 锁到 2.21），包名仍是
    `com.fasterxml.jackson.annotation`；本仓库 129 处 `@JsonProperty` 与全部 `@JsonInclude` / `@JsonIgnore` 原样有效。
    依赖树实测 `tools.jackson.core:jackson-databind:3.1.9` → `com.fasterxml.jackson.core:jackson-annotations:2.21` +
    `tools.jackson.core:jackson-core:3.1.9`，无 Jackson 2 databind 残留。
  - **要改的是类型 import**：凡从 SDK 接过 Jackson 对象的业务代码，需把 `com.fasterxml.jackson.databind` /
    `com.fasterxml.jackson.core` 换成 `tools.jackson.databind` / `tools.jackson.core`，涉及
    `BotEvent.getRaw()`、`Payload.getD()`、`QQBotScope` / `QQBotEventBus.onRaw(Consumer<JsonNode>)`、
    `HttpApiClient.executeRaw()`、`ArkData.getFields()`、`JsonUtil.mapper()` / `tree()` / `fromJson(JsonNode, Class)`。
    只调 `client.group().sendText(...)` 这类纯 POJO 接口的代码不用动。
  - **与 Jackson 2 可共存**：两个大版本包名不同、互不冲突，Spring Boot 3（Jackson 2）工程引入后两套并存；
    Spring Boot 4 原生管理 Jackson 3，与 SDK 同线。Java 基线不变：Jackson 3 全线要求 Java 17，SDK 本就是 `release=17`。
  - `JsonUtil` 的 mapper 改用 `JsonMapper.builder()`（Jackson 3 的 mapper 完全不可变，没有 `setSerializationInclusion` /
    `configure` 这类就地 setter），NON_NULL 通过 `changeDefaultPropertyInclusion` 表达；异常体系从受检
    `JsonProcessingException` 变为非受检 `tools.jackson.core.JacksonException`，对外仍统一包装成 `QQBotException`，抛出时机与文案不变。
  - 显式钉住 `DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES=false`：Jackson 3 把该默认值从 false 翻成 true，
    网关帧缺 `op` 这类基本类型字段时会从「按默认值解析」变成直接抛异常，与 SDK「容忍官方载荷字段缺省」的既有取向冲突。
  - 未钉住 `MapperFeature.SORT_PROPERTIES_ALPHABETICALLY`（Jackson 3 默认开启）：请求体字段顺序变为字母序，
    JSON 对象顺序对平台无语义，撤回/发送行为不受影响；如需与 2.x 报文逐字节对齐再显式关闭。
- **`qqbot-sdk-spring-boot-starter` 的编译基线仍是 Spring Boot 3.3.5**：starter 自身不引用 Jackson，
  Boot 3 与 Boot 4 工程都能直接引入，本次不跟随 Jackson 3 抬高 Boot 基线。

### 新增

- **群消息撤回错误码判定**（对齐官方 20261127「支持通过错误码区分消息已撤回与被其他成员撤回的场景」）：
  `ApiException` 新增三个语义判定，与既有 `isPendingAudit()` / `isRateLimited()` 同一套路，业务侧无需再硬编码 `getErrCode()`：
  - `isRecalledByOtherMember()` → `40064009`，消息已被**其他成员**撤回；
  - `isAlreadyRecalledByBot()` → `40064010`，消息已被**本机器人**撤回，无法重复操作；
  - `isRecallWindowExceeded()` → `40064004`，已超出发送后 2 分钟的撤回时限。

### 变更（文档）

- `GroupApi.recall(groupOpenid, messageId)` 的 javadoc 补齐官方[撤回群聊消息-错误码](https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages_message_id.delete.html)
  全表：`40061001` 请求参数无效、`40062003` 无操作权限、`40064004` 超出撤回时限、`40064009` 被其他成员撤回、
  `40064010` 被本机器人撤回、`50065001` 撤回失败可重试，并逐条指向对应判定方法。
- `CONTRIBUTING.md` 写明 Jackson 3 的两条落地规则：注解包名不变；`@JsonSerialize` / `@JsonDeserialize` / `@JsonNaming` /
  `@JsonPOJOBuilder` 这类 **databind 自带注解**在 3.x 位于 `tools.jackson.databind.annotation`，误写旧包名时只要 classpath 上还有
  Jackson 2 databind 就**能编译、但被 Jackson 3 静默忽略**，不报错也不警告。
- `README.md` 安装一节说明 SDK 内置 Jackson 3 后对外暴露的类型与共存关系；AI 技能包版本升到 `2.0.2`，
  `api-reference.md` 由 `scripts/gen-api-reference.py` 重新生成，`recipes.md` 的 R7 撤回配方补上错误码判定写法。

### 测试

- 新增 `HttpApiClientTest#distinguishesGroupRecallErrorCodes`：用 MockWebServer 回放 `40064009` / `40064010` / `40064004`
  三种撤回失败响应，断言三个判定方法各自命中且互不误判。

## [2.0.1] - 2026-11-23

> **已发布到 Maven Central**（`cn.meilinkj.qqbot`：`qqbot-sdk` 与 `qqbot-sdk-spring-boot-starter`，含 sources/javadoc/签名；
> `qqbot-sdk-example` 不发布）。这是 2.0 线的首个公开发布，旧坐标 `qqbot-sdk-core` / `qqbot-sdk-api` 停留在 1.1.0 不再更新。
> 对齐官方 [`api-v2` 更新记录 20261117](https://bot.q.qq.com/wiki/develop/api-v2/changelog.html)，并修复 `RESUMED` 事件构造缺陷。
> 无破坏性变更，接口签名与配置项完全不变，1.x/2.0.x 工程可直接升级。
> 全量 `mvn clean test` **213 项**通过（qqbot-sdk 187 + spring-boot-starter 26）。

### 修复

- **`RESUMED` 事件永远收不到**：官方在「恢复登录态 Session」一节规定 Resume 成功后的
  `d` 是**空字符串**（`{"op":0,"s":2002,"t":"RESUMED","d":""}`），而 `EventType` 的强类型工厂此前只兜
  `d == null`，空串直接交给 Jackson 反序列化 → 抛 `QQBotException: JSON 反序列化失败: ResumedEvent`。
  现象是每次断线重连恢复成功都刷一条 ERROR、事件被丢弃并计入 `dropped`（运维侧 `dropped > 0` 会被当成
  「正在丢用户消息」而误报），订阅 `ResumedEvent` 的代码永远不触发。
  现在「缺失 / `null` / 空字符串」一律按无事件内容构造空对象，事件照常分发（原始 `d` 仍由
  `BotEvent.getRaw()` 保留）。**结构不符的载荷（数组、数字、非空字符串）仍按畸形事件丢弃并计数**，
  不会伪装成字段全空的假事件送给业务。
  网关生命周期回调不受本缺陷影响：`onConnected(sessionId, true)` 走 `GatewayClient` 自身分支，在事件总线之前。
  已发布的 **1.0.0 / 1.1.0 同样存在此缺陷**（Central 构件不可改动，需升级至 2.0.1 才修复）。

### 变更（文档）

- **群聊被动回复时效**：`msg_id` 有效期由 **5 分钟**更正为 **60 分钟**（2026-11-17 起官方放宽）；
  同一 `msg_id` 回复次数补充「机器人开发者为该群群主或管理员时由 5 次放宽到 **50 次**」。
  涉及 `GroupApi` 类与方法的 javadoc。
- **群消息 `msg_id` 私聊回复**：`C2CApi.replyText(...)` 明确支持传入**群消息**的 `d.id`，即私聊回复该群消息的
  发送者（2026-11-17 起支持）。补充三条约束：需好友关系、时效与次数按**群聊**规则计算、**与群内回复共用次数上限**。
  `GroupApi` 与 `C2CApi` 双向交叉说明，`skill/references/recipes.md` 新增对应配方。
- **去重 TTL 的理由更正**：`QQBotConfig.dedupeTtlMs` 与 `QQBotDedupe` 原注释称「与被动回复窗口对齐」，
  实际它覆盖的是**网关 `RESUME` 补发**造成重复投递的时间窗，与回复时效无关。**默认值仍为 300 秒不变**，
  不因群聊窗口放宽到 60 分钟而调整。
- AI 技能包：`SKILL.md` 规则表补充上述两条；`api-reference.md` 由 `scripts/gen-api-reference.py` 重新生成，
  标题版本号改为自动取自根 `pom.xml`（不再需要手改），并新增「被动回复时效」约定条目。

## [2.0.0] - 未单独发布（变更全部并入 2.0.1）

> **2.0.0 是全新基线，与 1.x 不兼容。** 构件形态、事件订阅入口与机器人实例模型全部重新设计，
> 不提供兼容层，也不保留 1.x 的方法别名。1.x 工程升级需按下面「破坏性变更」逐条改写代码；
> 已发布的 1.0.0 / 1.1.0 在 Maven Central 上原样保留，不受影响。
> 下文 1.2.0 一节（未单独发布）的全部变更随 2.0.0 一起生效。

### 破坏性变更（1.x → 2.0）

- **构件合并**：`qqbot-sdk-core` 与 `qqbot-sdk-api` 合并为单一 `cn.meilinkj.qqbot:qqbot-sdk`，Java 包名不变
  （`cn.meilinkj.qqbot.api.*` 与 `cn.meilinkj.qqbot.core.*` 打进同一个 jar）。依赖只写一个坐标即可。
- **事件订阅入口**：1.x 挂在 client 上的 `onXxx(...)` 系列订阅方法全部移除，统一走事件总线 `client.bus()`
  （`QQBotEventBus`）：`on(Class...)` 强类型订阅、`intercept(Class...)` 拦截器、`onRaw(String, ...)` 原始订阅、
  `scope(pluginId)` 归属登记；返回 `QQBotHandle`，`cancel()` 单条注销。
- **机器人实例模型**：新增 `cn.meilinkj.qqbot.runtime` 包，`QQBot` 为单台门面、`QQBotManager` 负责多台实例的
  动态增删改与热更新；多机器人不再靠业务侧自己 `new QQBotClient` 并手工管理生命周期。
- **事件基类**：`BotEvent` 新增 `bot()` / `botName()`，事件自带来源实例；处理器内回复统一写
  `event.bot().client().group().replyText(...)`，多台机器人同时在线不会串凭证。
- **Starter 注解改名**：`@QQBotEvent` → `@QQBotListener`；新增 `@QQBotInterceptor`（`failClosed` / `byConversation`）；
  `@QQBotLifecycle` 的订阅参数改为密封接口 `GatewayLifecycleEvent` 的四个记录
  （`Connected` / `Reconnecting` / `Fatal` / `Shutdown`）；三者统一支持 `bots = {"实例名"}` 定向与 `order` 排序。
- **Starter 配置结构**：改为三级继承 `qqbot.shared` → `qqbot.bots.<name>` → SDK 默认值，并新增
  `qqbot.bots.<name>.auto-start` / `passive` / `tags`。1.x 平铺在 `qqbot.*` 下的实例参数需下沉到 `qqbot.bots.<name>`；
  新增 `qqbot.attach-at-startup`、`qqbot.fail-on-unknown-bots` 两个总开关。

### 新增

- core：事件总线内核 `QQBotEventBus`——同一分区（会话/频道）内严格串行、跨分区并行（`byConversation` 分区键），
  拦截器链与 `Decision` 放行/短路、待决超时 `decisionTimeoutMs`，有界队列满时丢弃并计数告警
  （**绝不阻塞 WebSocket 读线程**），内置 `eventId` 去重（`dedupeEnabled`，默认关闭），
  `stats()` / `describe()` / `handles()` 输出运行期诊断。
- plugin：`QQBotPlugin`（`id` / `order` / `bind(QQBotScope)`）与 `QQBotPluginRegistry`
  （`register` / `enable` / `disable` / `unregister`），功能可在运行期装卸；
  `QQBotScope` 记录订阅归属，插件卸载即摘干净它登记的全部处理器与拦截器。
- runtime：`QQBotConfigSource` SPI 与 `InMemoryQQBotConfigSource`；`QQBotDefinition`（`autoStart` / `passive` / `tag`）、
  `QQBotStatus`、`QQBotManagerListener` 与 `QQBotManager` 的 `add` / `update` / `remove` / `sync` / `attach` / `startAll` /
  `stopAll` / `describe`，`sync` 返回 `Diff(added, updated, removed, unchanged)`；改配置即增删改实例，无需重启进程。
- api：`MaterialApi`（`client.material()`）素材管理 4 端点——`prepare` / `putImage`（presigned 直传取 ETag）/
  `complete` / `listImages` / `deleteImage`，另有三步编排 `uploadImage(fileName, bytes)` 与
  Markdown 引图拼装 `markdownImage(...)`；`HttpApiClient` 相应新增 `putBinaryForEtag`。
- api：`ChannelApi.sendImageFile(...)` 支持官方 `multipart/form-data` 直传 `file_image`（对象/数组字段按官方约定
  序列化为 JSON 字符串表单字段），`HttpApiClient` 相应新增 `postForm`。
- api：`MessageMarkdown` 补官方自定义模板参数 `params`（`Param(key, values)`）与 `force_verify_image_resource`。
- api：`InlineContent` 内嵌格式工具——`atUser` / `atEveryone` / `cmdEnter` / `cmdInput` / `channel` / `emoji`，
  只生成官方最新标签写法（旧协议 `<@userid>`、`@everyone` 已弃用），指令文本按官方 100 字符上限校验并 urlencode。
- core：`EventType` 登记官方已给出事件体、但此前未建模的 9 个事件——`OPEN_FORUM_THREAD_CREATE/UPDATE/DELETE`、
  `OPEN_FORUM_POST_CREATE/DELETE`、`OPEN_FORUM_REPLY_CREATE/DELETE` 对应 `OpenForumEvent`，
  `AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER/EXIT` 对应 `AudioOrLiveChannelMemberEvent`。
  官方「事件订阅 Intents」清单未公布这两类的位移值，故 `getIntent()` 返回 `null`，不凭空补位，
  需要时按平台授予的掩码用 `QQBotConfig.builder(...).intents(long)` 订阅。
- starter：注解式订阅按 Bean 扫描装配为同名插件（`id` = Bean 名），可 `bot.plugins().disable("beanName")` 运行期停用；
  AOP 代理（JDK 与 CGLIB）方法均可解析；`qqbot.fail-on-unknown-bots=true` 时声明了不存在的实例名直接启动失败，
  默认关闭并在首次全量同步后打 WARN。
- starter：**允许零机器人启动**——`qqbot.bots` 一段都不写不再是配置错误，应用照常起来（此时跳过挂载 properties
  配置源，实例清单不受任何推送覆盖），机器人由管理界面在运行期通过 `QQBotManager.add(...)` 添加；
  需要持久化的托管型系统仍可自行提供 `QQBotConfigSource` Bean 接管（写了凭证缺了照旧启动即报错）。
- runtime：`add` / `update` / `remove` 在已挂载配置源时打 WARN，提示手工改动会在下一次推送时被配置源覆盖，
  避免「界面加的机器人过一阵自己消失」这类只能从日志里找的坑。
- example：改为 2.0 多实例 + 插件示例（主力 + 备机 `passive`、黑名单先于回声的 `order` 演示）。
- 测试：新增事件内核行为大套件 `QQBotEventKernelTest`、`QQBotPluginRegistryTest`、`QQBotManagerTest`、
  `MaterialApiTest`、`ChannelApiTest`、`InlineContentTest`，starter 订阅注册器与多实例配置用例同步补齐；
  零机器人启动（空清单不挂载、运行期 `manager.add` 生效、手工改动被配置源覆盖）各补一条用例锁定语义；
  全量 `mvn clean test` **210 项**通过（qqbot-sdk 184 + spring-boot-starter 26）。

### 修复

- core：`QQBotEventBus.dispatch` 对反序列化失败与用户分区键提取异常兜底，异常不再沿 WebSocket 读线程上抛打死事件入口。
- core：事件总线停机排空——`Lane` 增加在跑任务计数，`shutdown()` 等到「队列空且无在跑」为止，
  不再漏等最后一条正在执行的事件；排空超时后的残余任务丢弃并计数告警。
- core：网关引入连接代际（connectGeneration）隔离陈旧 socket 回调，`stop()` 后立即 `start()` 不会再走出两条并存连接；
  心跳任务句柄可取消，旧连接的 closed/heartbeat 不再干扰新一轮重连状态机。
- core：`EventTargets.minimize` 不再剔除父类订阅——同时声明 `{GuildEvent, GuildCreateEvent}` 时
  `GuildUpdateEvent` 等兄弟子类事件此前会漏分发。
- runtime：`QQBotManager` 增加关闭标志与旧配置源退订，装配失败（监听器抛异常）只跳过该台 `start()`
  并打 ERROR，实例保持注册可手工启动；`QQBot.start()` 异常后不再永久卡在 CONNECTING 态。
- starter：两个自动装配 Bean 补 `@ConditionalOnMissingBean`；无关 prototype Bean 不再因订阅扫描被强制实例化校验而炸掉启动。

## [1.2.0] - 未发布（变更全部并入 2.0.0）

### 新增

- core：凭证获取阶段错误分类。新增 `QQBotAuthException`（`getPlatformCode()` / `isFatal()`），
  `AccessTokenManager` 按官方公共错误码表把换 token 失败分为两类：
  10001 账号异常、10004 机器人不存在、11241/11243 token 缺失或校验不通过、
  11251/11261/11275 appid 错误或缺失、11253 未获接口权限、11254 接口被封禁、
  11262 不支持 Bot Token 调用、11265 机器人已封禁 → 永久错误（`isFatal()=true`）；
  11242/11252/11263/11281 系统错误、HTTP 429/5xx、网络异常与未知错误码 → 暂时错误可重试。
- core：`GatewayLifecycleListener` 网关生命周期回调（`onConnected` / `onReconnecting(attempt, delayMs, mode)` /
  `onFatal(code, message)` / `onShutdown`），经 `client.onGatewayLifecycle(...)` 注册；
  `GatewayClient` 新增 `addLifecycleListener()` / `isFatal()` / `getFatalCode()` / `getFatalReason()`，
  宿主应用可据此感知凭证异常并停管，不再依赖外部轮询探测。
- core：`QQBotConfig.reconnectSameErrorLimit(int)` 同错误码熔断阈值，默认 5，设为 0 关闭；
  Starter 新增配置键 `qqbot.reconnect-same-error-limit`。
- starter：容器内所有 `GatewayLifecycleListener` Bean 自动注册到网关生命周期回调。
- starter：注解式事件订阅 `@QQBotEvent`（`cn.meilinkj.qqbot.spring.annotation`）——方法参数类型推断订阅的事件，
  `value({A.class, B.class})` 支持一个方法订阅多种类型，参数为 `BotEvent` 时接收全部事件（未建模事件走 `GenericEvent`）；
  与接口式 `EventListener` Bean 自动共存，执行线程仍为事件分发线程池，类级 `@Order` 决定注册先后，
  签名非法（参数个数/类型不符）启动阶段直接抛 `IllegalStateException` 快速失败。
- starter：注解式网关生命周期订阅 `@QQBotLifecycle`——密封接口 `GatewayLifecycleEvent` 的四个记录
  `Connected(sessionId, resumed)` / `Reconnecting(attempt, delayMs, mode)` / `Fatal(code, message)` / `Shutdown()`
  与 `GatewayLifecycleListener` 四个回调一一对应，规则与 `@QQBotEvent` 一致。
- core/api：测试新增 `GatewayClientReconnectTest`（永久错误停连、同码熔断、fatal 后 start() 重启）
  与 `AccessTokenManagerTest` 错误分类用例；starter 新增 `QQBotAnnotatedListenerTest`
  （类型推断/多类型/全事件/生命周期分发/CGLIB 代理/非法签名快速失败）。
- api：补齐官方「服务端接口/频道管理」与「消息收发/表情表态」剩余全部 41 个 REST 端点，11 个新 API 类
  （均同步 + Async 成对，`QQBotClient` 提供访问器）：
  1. `GuildMemberApi`（`client.guildMember()`）频道成员 5 端点：子频道在线成员数、成员列表（after 游标）、
     身份组成员列表（start_index 翻页）、成员详情、删除成员（带体 DELETE，204）；成员/删成员仅私域机器人可用。
  2. `GuildRoleApi`（`client.guildRole()`）身份组 6 端点：列表、创建、修改、删除、成员加组/退组
     （role_id=5 子频道管理员需带 `channel` 请求体；color 为 ARGB HEX 转十进制）。
  3. `ChannelPermissionApi`（`client.channelPermission()`）子频道权限 4 端点：用户权限与身份组权限的
     查询/修改（add/remove 双十进制位掩码字符串，修改成功 204）。
  4. `GuildSpeakApi`（`client.guildSpeak()`）发言管理 4 端点：消息频率设置查询、全员/指定成员/批量成员禁言
     （全员与批量同路径 `PATCH /guilds/{guild_id}/mute` 靠 user_ids 区分；mute_seconds 为秒字符串、'0' 解除）。
  5. `AnnouncementApi`（`client.announcement()`）公告 2 端点：创建（消息公告/循环公告）、删除（message_id 支持 all 哨兵）。
  6. `PinApi`（`client.pin()`）精华消息 3 端点：添加、删除（all 哨兵）、获取（上限 20 条常量校验）。
  7. `ReactionApi`（`client.reaction()`）表情表态 3 端点：发表/删除（204 无体）、获取表态用户列表（cookie 翻页）；仅频道场景。
  8. `ScheduleApi`（`client.schedule()`）日程 5 端点：列表（since 毫秒）、详情、创建、修改、删除（204）。
  9. `ChannelAudioApi`（`client.channelAudio()`）音频 3 端点：音频控制（status 0~3）、机器人上麦/下麦（空对象响应）。
  10. `ThreadApi`（`client.thread()`）论坛帖子 4 端点：列表（is_finish 翻页）、详情、发表（异步 task_id + 秒级时间戳）、删除（204）。
      注意响应模型 `Thread` 与 `java.lang.Thread` 同名，业务侧建议全限定引用。
  11. `ApiPermissionApi`（`client.apiPermission()`）接口授权管理 2 端点：获取频道可用权限列表、发送授权链接
      （官方默认每频道每天 3 条，最终需频道管理员点击确认）。
- api/core：`core.model.channel.User` 补充官方成员接口示例中的 `public_flags` / `system` 字段；
  频道成员接口复用 core 的 `Member` / `User` 模型，不重复建模。
- 官方「服务端接口/频道管理/小程序相关」两页经核实**不适合服务端封装**（开放数据域加密仅为背景说明、
  获取频道和当前人信息为小程序前端 `qq.getGuildInfo` 能力），不实现；接口与事件对照表如实标注。
- 测试新增频道成员/身份组/子频道权限/发言管理/公告/精华/表态/日程/音频/帖子/接口授权 11 个 MockWebServer 测试类，
  全量 92 → **141 项**（core 40 + api 90 + starter 11）。

### 变更

- core：`GatewayClient` 遇到永久凭证错误不再无限退避重连——直接进入 fatal 终态、停止重连并回调
  `onFatal`，修复凭证（appId/appSecret 或机器人状态）后显式调用 `start()` 才会重新连接。
  修复此前 `code=10004 机器人不存在` 一类凭证问题下指数退避无限重试、刷爆日志并浪费接口配额的问题。
- core：WebSocket 关闭码为官方「RESUME 与 IDENTIFY 均不可重试」的 4001/4002/4010/4011/4012/4013/4014
  时同样停连（原 4914/4915 停止规则保留），需修改 intents/shard/version 配置或补平台权限后重新 `start()`。
- core：熔断兜底：同一业务错误码或 WS 关闭码连续失败达到 `reconnectSameErrorLimit` 次即停连并回调
  `onFatal`；连接成功（READY/RESUMED）或错误码变化时计数重置；无错误码的网络类异常不计入熔断。

### 文档

- Wiki：按官方 api-v2 目录树全量重构为四章（`01-起步指南` / `02-服务端接口` / `03-附录` / `04-更新日志`）
  共 136 页 + 首页 `00-home.md`，每一级官方章节对应一个 Gitee 嵌套子目录、末级目录里才是文章页；旧十目录 38 页全部删除。
  新版式硬规则：文章不再写「最后修改时间」「相关页面」「上一章/下一章」（`scripts/update-wiki-meta.py`
  对 Wiki 停用）；每篇事件文章给编程式 + 注解式双示例；未封装的官方功能保留页面并附
  `HttpApiClient.executeRaw` 原始调用通道写法；页内按功能标注「1.2.0+」，不写版本发布状态。
- README / CONTRIBUTING：Wiki 导航表与文档规范同步为四章新结构与新写作规则。
- Wiki / README / Skill：41 个新封装端点全量同步——`03-附录/01-官方接口对照表.md` 原「SDK 未封装」6 张
  ⛔ 小表改为真实 SDK 调用（未封装仅剩小程序 2 页与 Webhook），34 个功能页改写为 SDK 用法；
  skill 三件套新增 11 个 API 类签名与 R17（频道禁言）/R18（身份组与子频道权限）模板（R1~R16 → R1~R18），
  `dist/qqbot-sdk-skill.zip` 重打。

## [1.1.0] - 2026-11-19

### 新增

- api：`BotApi`（`client.bot()`）机器人信息接口，对齐官方「服务端接口/机器人」章节：
  获取机器人详情（GET /users/@me）、获取机器人频道列表（GET /users/@me/guilds，支持
  before/after/limit 分页）、获取机器人群内状态（GET /v2/groups/{group_openid}/bot_state，
  仅白名单机器人可用）、生成分享链接（POST /v2/generate_url_link，callback_data≤32 字符）。
- api：响应模型 `BotInfo` / `BotGuild` / `GroupBotState` / `ShareLinkResponse`。
- api：`GroupManageApi`（`client.groupManage()`）群聊管理接口，对齐官方「服务端接口/群聊管理」
  全部 16 个端点：群基本信息、群成员列表/信息（白名单）、批量移除成员、群黑名单查询/操作、
  禁言状态查询/成员禁言设置、入群申请列表/审批、入群自动审批策略（查询/创建/修改/删除/执行/白名单号码）。
- api：模型 `GroupInfo` / `GroupMember` / `Page<T>` / `BlacklistEntry` / `BlacklistOperateResult` /
  `MuteSetting` / `JoinRequest` / `JoinApprovalStrategy` / `StrategyOperateResult` /
  `StrategyWhitelistResult` 与请求体 `MuteSettingRequest` / `BlacklistUserRequest` /
  `JoinApprovalOpRequest` / `JoinApprovalStrategyRequest` / `JoinApprovalStrategyUpdateRequest` /
  `StrategyGroupAction` / `StrategyWhitelistUsersRequest`。
- core：`Intents` 补齐官方 `GROUP_MEMBER_EVENT(1<<24)` 群成员事件位。
- core：事件模型与 `EventType` 对齐官方新增 4 个类型化事件——
  `GroupMemberAddEvent`（GROUP_MEMBER_ADD 群成员加入）、`GroupMemberRemoveEvent`
  （GROUP_MEMBER_REMOVE 群成员退出）、`GroupJoinRequestEvent`（GROUP_JOIN_REQUEST 用户申请加群，
  含 verify_info/auto_approved，仅机器人群管理员可收）、`SubscribeMessageStatusEvent`
  （SUBSCRIBE_MESSAGE_STATUS 订阅消息授权状态变更）。
- core：把官方有事件页、此前只走 `GenericEvent` 的 9 个事件补成强类型（字段逐条取自官方事件页字段表与示例 JSON）：
  `GuildCreateEvent` / `GuildUpdateEvent` / `GuildDeleteEvent`（GUILD_CREATE/UPDATE/DELETE，共享基类 `GuildEvent`，
  含 id/name/icon/owner_id/member_count/max_members/description/joined_at/op_user_id；Update 为变更后数据、
  Delete 为变更前数据且官方无差分字段）、`ChannelCreateEvent` / `ChannelUpdateEvent` / `ChannelDeleteEvent`
  （CHANNEL_CREATE/UPDATE/DELETE，共享基类 `ChannelEvent`，含 id/guild_id/name/type/sub_type/position/owner_id/op_user_id）、
  `FriendDelEvent`（FRIEND_DEL，含内联 `FriendAuthor.union_openid`，官方示例未出现 author 故按可空处理）、
  `C2CMsgReceiveEvent` / `C2CMsgRejectEvent`（C2C_MSG_RECEIVE/REJECT 单聊主动消息开关，openid+timestamp）。
- core：`GUILD_MEMBER_*`、`MESSAGE_REACTION_*`、`FORUM_*`、`AUDIO_*` 共 17 个事件**继续**以 `GenericEvent` 分发——
  官方 api-v2 仅在「事件订阅 Intents」清单列出事件名，无事件页、无事件体字段规格（`GUILD_MEMBER_*` 连对象模型页都没有），
  按「官方文档唯一依据」原则不凭空建模；用 `client.onRaw(事件名, consumer)` 或 `on(GenericEvent.class, e -> e.getRaw())` 接。
- core：`HttpApiClient` 新增 PATCH 支持（修改入群自动审批策略接口使用）。
- api：`ChannelManageApi`（`client.channelManage()`）对齐官方「服务端接口/频道管理」全部 6 个端点：
  获取频道详情（GET /guilds/{guild_id}）、子频道列表（GET /guilds/{guild_id}/channels）、
  创建子频道（POST .../channels）、子频道详情/修改（GET、PATCH /channels/{channel_id}）、
  删除子频道（DELETE /channels/{channel_id}）；模型 `Guild` / `Channel`（含官方类型常量）与
  请求体 `ChannelCreateRequest`（text/voice/category，分组 position≥2）/ `ChannelUpdateRequest`（rename/move）。
- api：`MenuApi`（`client.menu()`）查询与修改全局自定义菜单（GET、PUT /v2/menu，仅单聊场景、全量覆盖，
  最多 10 项、二级菜单最多 5 项、链接必须 https）；模型 `Menu` / `MenuItem` / `SubMenuItem` / `MenuSwitch`
  / `MenuUpdateRequest` / `MenuResponse` / `VersionResponse`。
- api：`PanelApi`（`client.panel()`）对齐官方指令面板 6 个端点：面板列表（GET /v2/panels?scope&cursor&limit，
  cursor 分页 `Page<PanelRecord>`）、创建（POST /v2/panels，返回 panel_id）、详情（GET /v2/panels/{panel_id}）、
  修改（PUT，覆盖元素与备注、不影响关联对象）、删除（DELETE）、关联对象增删（PUT /v2/panels/{panel_id}/target，
  op=add/del，单次≤20）；模型 `Panel` / `PanelItem` / `PanelRecord` / `PanelCreateResponse` 与请求体
  `PanelCreateRequest` / `PanelUpdateRequest` / `PanelTargetRequest`（含 channel/dm 仅 all 等官方约束本地校验）。
- api：`C2CApi` 补齐官方单聊剩余 2 个端点——流式发送消息（POST /v2/users/{user_openid}/stream_messages，
  50 QPS，`StreamMessageRequest` append/replace + input_state 1/10 + index 递增，`StreamMessageResponse`
  首片返回 stream_msg_id）与获取用户基本信息（GET /v2/users/{user_openid}/info，10 QPS，`UserInfo`）。
- api：`GatewayInfoApi`（`client.gatewayInfo()`）暴露官方 GET /gateway（获取通用 WSS 接入点），
  模型 `GatewayInfo`；SDK 建连时内部已自动调用，业务侧可用于探活或自建长连接。
- core：`HttpApiClient` 新增 `putAsync(path, body, responseType)`（菜单/面板 PUT 异步调用）。
- api：分页/查询串工具抽为 `support.Paging`（cursor、参数拼接、`Page<T>` 解析），群聊管理与指令面板共用。
- api：`GatewayInfoApi.getGatewayBot()` / `getGatewayBotAsync()` 对齐官方 GET /gateway/bot
  （官方页面「获取带分片 WSS 接入点」`api-v2/openapi/wss/shard_url_get`），模型 `GatewayBotInfo`
  返回 `url` + `shards`（平台建议分片数）+ `session_start_limit`（total / remaining / reset_after /
  max_concurrency）。多进程分片部署前先用它确定 `QQBotConfig.shard(shardId, numShards)` 的 numShards。

### 修复

- skill：`references/recipes.md` 与 `SKILL.md` 删除错误的「4004 鉴权失败」关闭码——官方错误码表
  与网关关闭码表中均无 4004；HTTP 认证失败是状态码 401（SDK 自动刷新 token 后重试），网关侧鉴权/
  意图问题表现为 4013/4014，下架与封禁为 4914/4915。
- api：`GroupInfo` / `GroupMember` 三处 Javadoc 字段语义按官方口径修正——`group_finger_memo` 是
  群简介而非 QQ 群号码；`member_role` 取值为 member / admin / owner（原写作 common）；
  `union_group_openid` 为绑定三方应用后的跨应用关联群 openid。
- skill：`references/api-reference.md` 与源码签名对齐——补 `MessageMarkdown.setContent` /
  `setForceVerifyImageResource` 并标注 `setTemplateId` / `setCustomTemplateId` 已废弃、
  `InputNotify.typing` 秒数范围 1~60、`MessageAuditedEvent` 审核结论在事件对象的 `isPass()` 上、
  删除「官方文档没有 /gateway/bot 接口页」的错误结论（见上方新增条目）。

### 变更

- api：全部公开方法 Javadoc 首行统一为「官方：HTTP方法 路径（官方中文名）」，IDE 悬浮即知对应官方接口。
- 单元测试增至 77 项（core 32 + api 41 + starter 4；本版本新增 `GroupManageApiTest` 6 项、
  `ChannelManageApiTest` 4 项、`MenuApiTest` 3 项、`PanelApiTest` 3 项、流式/用户信息/网关路径 2 项、
  群成员/入群申请/订阅授权事件解析 1 项、带分片网关接入点 1 项、
  频道与子频道变更事件解析 + 好友删除与单聊推送开关事件解析 2 项）。
- 文档：新增 `scripts/update-wiki-meta.py`，为 Wiki 每页页首写「最后修改时间」、页尾写「上一章 / 下一章」
  导航（线性串联，首尾回文档中心首页），改完 Wiki 重跑一次即可。
- 文档：确立「只写当前版本的正确用法」——不写从旧版本升级的步骤、不写旧页面地址迁移表、不做兼容别名，
  历史沿革统一放本 CHANGELOG；Home 的旧目录迁移对照表已删除，要求写进 CONTRIBUTING 与
  「8-集成与开发/5-构建与发布」文档同步清单。
- 文档：README 的 Wiki 导航表由旧四目录改为镜像官方章节层级的目录结构，并同步 AI Skill 模板数为
  R1~R16；Gitee Wiki 重构为「1-起步指南 … 10-更新日志」十目录，完整可运行示例集中在「9-附录/1-示例工程」。
- 文档：群聊「必须 @ 机器人才收消息」表述修正为 GROUP_AT_MESSAGE_CREATE（@机器人）+
  GROUP_MESSAGE_CREATE（平台开启「接收所有消息」后全量推送），与官方事件文档一致。
- 文档：Wiki 与 Skill 全面拆分**接口**与**事件**两条线，对齐官方 api-v2 的文档分型（接口=官方
  `autogen/api` / `server-inter` 的「HTTP 方法 + 路径」，事件=官方 `autogen/event` 的「事件名 + intents」）：
  新增「9-附录/3-官方事件覆盖对照表」（49 个事件名逐条对应事件类，含 17 个无事件体规格事件的
  `onRaw` 兜底说明与 READY/RESUMED 生命周期帧），「9-附录/2-官方接口覆盖对照表」收敛为纯接口表；
  消息总览、按钮与互动回执、入群申请与审批、频道消息与私信等功能页改为分小节列两张表；
  Home 覆盖总表拆成「一、服务端接口」「二、事件」两张；`client.gateway()` 与 `client.on(...)`
  从接口表移出。修正两处混用：`MESSAGE_AUDIT` 是 Intent 名（事件名只有 `MESSAGE_AUDIT_PASS` /
  `MESSAGE_AUDIT_REJECT`）、`AT_MESSAGE_CREATE` 属 `PUBLIC_GUILD_MESSAGES`(1<<30) 而非 `GUILD_MESSAGES`(1<<9)。
- 文档：AI Skill 同步两线口径——`SKILL.md` 新增硬约束「接口与事件不要混」、平台规则速记拆成
  「接口侧」「事件侧」两张表，`references/recipes.md` 顶部定义【事件】/【接口】行内标注并在 R1/R2/R14 落地，
  `references/api-reference.md` 事件表补事件名/Intent 区分与 3 个删除事件的建模来源说明。
- 文档：Spring Boot Starter 明确**不支持注解式事件监听**（无自定义注解扫描，SDK 事件不走
  `ApplicationContext.publishEvent`，Spring 原生 `@EventListener` 收不到机器人事件），
  Wiki「8-集成与开发/1-SpringBoot集成」补充三种可用写法与 `@Bean` lambda 写法。
- 文档：Wiki 新增「10-更新日志」目录，每个版本一页（`1-1.1.0`、`2-1.0.0`），对齐官方文档的
  「变更记录」章节；新增版本时按 `N-` 前缀建页并重跑导航脚本。
- 文档：`scripts/update-wiki-meta.py` 的「最后修改时间」精确到秒（`yyyy-MM-dd HH:mm:ss`）；
  README / CHANGELOG / CONTRIBUTING 的手写时间行同步改为秒级，并要求改动后一并更新。

## [1.0.0] - 2026-11-18

### 新增

- core：AccessToken 自动管理（60 秒过期窗口刷新、401 自动重取）、OpenAPI HTTP 客户端
  （同步/异步、指数退避重试、客户端限流、平台错误码与 trace_id 解析、201/202 等待审核语义）。
- core：WebSocket 网关（Hello/Identify/Heartbeat/ACK/Resume/Reconnect/InvalidSession 全 opcode，
  官方 intents 位掩码、关闭码处理规则、指数退避重连、seq 管理）。
- core：类型化事件模型与分发器（群@/群消息/单聊/机器人进出群/好友/互动/频道消息/审核等），
  未建模事件以 GenericEvent / 原始 JSON 兜底。
- api：群聊 V2（发送文本/Markdown/富媒体/卡片/键盘、被动回复 msg_seq 自动递增、撤回、
  URL/二进制/分片上传）、单聊 V2（另含输入中状态、互动召回）、频道消息与私信、互动事件回执。
- api：`QQBotClient` 统一入口（AutoCloseable）。
- spring-boot-starter：`qqbot.*` 配置属性、QQBotClient 自动装配、EventListener Bean 自动发现。
- example：环境变量驱动的最小回声机器人 Demo。
- 单元测试 53 项（协议常量、Payload、token 生命周期、HTTP 重试/错误解析、事件分发、
  请求序列化、分片上传全流程、接口路径、starter 装配）。
- 文档：README / CONTRIBUTING / ISSUE 模板 / CI；Javadoc 全量附官方文档锚点。