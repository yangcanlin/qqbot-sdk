# qqbot-sdk 2.0.4 API 速查

本页由 `python3 scripts/gen-api-reference.py . > skill/references/api-reference.md` 从 `qqbot-sdk` 与 starter 源码机械抽取：
方法签名、官方 path、频控数字、配置默认值都来自源码文本本身，脚本不补任何推测内容。
改 SDK 公开接口后重新生成，别手工增删签名。

## 写代码前先对齐的约定

- **订阅只走事件总线**：`client.bus().on(事件类).register(处理器)`；原始事件名用 `client.bus().onRaw("事件名", d -> ...)`。
- **接口与事件是两条线**：`client.group()/c2c()/channel()/...` 上的方法是**接口**（主动调用，有频控与权限前提）；`bus().on(事件类)` / `onRaw("事件名")` 收的是**事件**（平台推送，按「事件名 + intents」订阅）。`Intents.GROUP_AND_C2C_EVENT` 这类是 **Intent 名**，不能当事件名写进 `onRaw`；事件名是大写下划线形式，如 `GROUP_AT_MESSAGE_CREATE`、`MESSAGE_AUDIT_PASS`。
- **事件自带来源实例**：`event.bot()` / `event.botName()`，回复一律写 `event.bot().client()...`，多台机器人不串凭证。`BotEvent.getEventId()`（外层 `id`，被动回复的 `event_id`）与消息体里的 `msg_id` 用途不同，别混用。
- **网关生命周期**：编程式 `client.onGatewayLifecycle(listener)`；Spring 侧 `@QQBotLifecycle` 订阅 `GatewayLifecycleEvent.Connected / Reconnecting / Fatal / Shutdown`。`Fatal` 之后 SDK 停止重连，修复后需显式 `start()`。`ResumedEvent` 的官方载荷 `d` 是空字符串（`"d": ""`），**没有字段可读**，判断会话恢复成功请用 `onConnected(sessionId, resumed=true)`。
- **多实例运行时**：`QQBotManager` + `QQBotConfigSource`，运行期增删改实例，`passive` 做主备。
- **插件模型**：`QQBotPlugin.bind(QQBotScope)` 声明订阅与拦截，`bot.plugins().register(plugin)` 安装，可整体停用/卸载。
- **两级配置**：`qqbot.shared.*`（全局默认）+ `qqbot.bots.<实例名>.*`（实例覆盖，优先级更高）。
- **注解式订阅**：`@QQBotListener`（事件类型取方法参数）与 `@QQBotInterceptor`（返回 `Decision`）。
- **异步版按需存在**：只有下方标注 `+async` 的同步方法才有 `CompletableFuture<T> xxxAsync(同参数)`，上传、`replyText` 这类便捷方法没有异步版，别凭空调 `xxxAsync`。
- **被动回复时效**：群聊 msg_id 自 2026-11-17 起 **60 分钟**内有效（原 5 分钟），同一 msg_id 最多回复 **5 次**、机器人开发者是该群群主或管理员时放宽到 **50 次**；单聊 msg_id 60 分钟内有效、最多 **4 次**。**群消息的 msg_id 也能传给 `client.c2c().replyText(userOpenid, msgId, text)` 私聊回复发送者**（要求双方是好友），有效期与次数按群消息规则算且**与群内回复共用上限**。`replyText` 内部按 msg_id 自动递增 `msg_seq`；过期、超次数、无权限一律抛 `ApiException`（带平台错误码与 `traceId`）。

## 零、依赖与入口

| 项 | 值 |
| --- | --- |
| 单模块构件 | `cn.meilinkj.qqbot:qqbot-sdk`（core 与 api 同一坐标） |
| Spring Boot 3.x | `cn.meilinkj.qqbot:qqbot-sdk-spring-boot-starter` |
| Java | 17+ |
| API 类数量 | 22 个（`QQBotClient` 不计入），访问器见下表 |
| 门面类 | `QQBotClient`（单机直连）、`QQBot` / `QQBotManager`（多实例，`cn.meilinkj.qqbot.runtime`） |
| 订阅入口 | `client.bus()` → `QQBotEventBus`（订阅、拦截、去重、诊断都在这里） |

### QQBotClient 访问器

| 访问器 | 类 |
| --- | --- |
| `client.announcement()` | `AnnouncementApi` |
| `client.apiPermission()` | `ApiPermissionApi` |
| `client.bot()` | `BotApi` |
| `client.c2c()` | `C2CApi` |
| `client.channel()` | `ChannelApi` |
| `client.channelAudio()` | `ChannelAudioApi` |
| `client.channelManage()` | `ChannelManageApi` |
| `client.channelPermission()` | `ChannelPermissionApi` |
| `client.gatewayInfo()` | `GatewayInfoApi` |
| `client.group()` | `GroupApi` |
| `client.groupManage()` | `GroupManageApi` |
| `client.guildMember()` | `GuildMemberApi` |
| `client.guildRole()` | `GuildRoleApi` |
| `client.guildSpeak()` | `GuildSpeakApi` |
| `client.interaction()` | `InteractionApi` |
| `client.material()` | `MaterialApi` |
| `client.menu()` | `MenuApi` |
| `client.panel()` | `PanelApi` |
| `client.pin()` | `PinApi` |
| `client.reaction()` | `ReactionApi` |
| `client.schedule()` | `ScheduleApi` |
| `client.thread()` | `ThreadApi` |

## 一、接口方法（按 API 类）

### BotApi — 入口 `client.bot()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `BotInfo getBot()` `+async` —— 官方：GET /users/@me（获取机器人信息）；50 QPS。返回 id、名称、头像、share_url、welcome_msg 等。
- `List<BotGuild> getGuilds()` —— 官方：GET /users/@me/guilds（获取频道列表）；50 QPS，默认单页最多 100 条。
- `List<BotGuild> getGuilds(String before, String after, Integer limit)` —— 分页获取机器人加入的频道列表。 before 读取此 guildId 之前的数据（设置时先反序再分页）；after 与 before 同时设置时 after 无效。
- `GroupBotState getGroupBotState(String groupOpenid)` `+async` —— 官方：GET /v2/groups/{group_openid}/bot_state（获取机器人群内状态）；30 QPS，仅白名单机器人可用（否则 err_code=11253）。 返回入群时间、主动消息开关、接收消息设置、群内角色，以及 2026-12-11 起新增的管理员权限项 `admin_permissions`。
- `ShareLinkResponse generateShareLink(String callbackData)` —— 官方：POST /v2/generate_url_link（生成分享链接）；50 QPS，邀请用户添加机器人为好友。 callbackData 可为 null，最长 32 字符，用户添加后透传给开发者。

### GroupApi — 入口 `client.group()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `SendMessageResponse sendMessage(String groupOpenid, MessageRequest request)` `+async` —— 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）；100 QPS。 完整请求体，支持文本/Markdown/富媒体/卡片/键盘。
- `SendMessageResponse sendText(String groupOpenid, String content)` —— 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）主动文本消息。
- `SendMessageResponse replyText(String groupOpenid, String msgId, String content)` —— 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）被动回复，自动分配递增 msg_seq （同一 msg_id 最多 5 次，机器人开发者是该群群主或管理员时 50 次；60 分钟内有效）。 msgId 来自 GROUP_AT_MESSAGE_CREATE / GROUP_MESSAGE_CREATE 事件的 d.id。
- `SendMessageResponse replyMarkdown(String groupOpenid, String msgId, String markdown)` —— 官方：POST /v2/groups/{group_openid}/messages（发送群聊消息）Markdown（msg_type=2）被动回复， 自动分配递增 msg_seq，时效与次数规则同 `#replyText`。 `msg_id` / `msg_seq` 是请求体顶层字段，与 `msg_type` 无关：官方「Markdown + 键盘」 请求示例本身就带这两个字段，所以 Markdown 同样算被动回复， 不消耗主动消息额度 。 2026-04-23 起单聊与群聊的自定义 Markdown 能力对所有机器人开放，无需申请 Markdown 模板 （频道场景仍需内邀）。 传 markdown 后顶层 `content` 必须为空，否则平台判参数冲突（`22006` / `304061`）。
- `SendMessageResponse replyMarkdown(String groupOpenid, String msgId, MessageMarkdown markdown)` —— 同上，改用完整 `MessageMarkdown`（模板参数、`force_verify_image_resource` 等）。
- `SendMessageResponse replyMarkdownAt(String groupOpenid, String msgId, String markdown, String memberOpenid)` —— Markdown 被动回复并 @ 指定群成员，等价于把 `InlineContent#atUser(String)` 拼在正文最前面。
- `SendMessageResponse replyMarkdownWithReference(String groupOpenid, String msgId, String markdown, String refMsgIdx)` —— Markdown 被动回复并以引用气泡关联原文（官方 `message_reference`，可与 `msg_id` 同时携带）。
- `SendMessageResponse replyMarkdownWithKeyboard(String groupOpenid, String msgId, String markdown, Keyboard keyboard)` —— Markdown 被动回复并附带内嵌键盘（按钮回调走 `INTERACTION_CREATE` 事件）。
- `SendMessageResponse sendImageByUrl(String groupOpenid, String imageUrl)` —— 官方：POST files + POST messages（上传群聊富媒体并发送图片消息，file_type=1）一步完成。
- `void recall(String groupOpenid, String messageId)` `+async` —— 官方：DELETE /v2/groups/{group_openid}/messages/{message_id}（撤回群聊消息）；10 QPS，仅支持 2 分钟内；管理员机器人可撤回群成员消息。 文档 失败以 `ApiException` 抛出，官方错误码（2026-11-27 起区分两种「已撤回」场景）： `40061001` 请求参数无效、`40062003` 无操作权限、`40064004` 已超出撤回时限 （`ApiException#isRecallWindowExceeded()`）、`40064009` 消息已被 其他成员 撤回 （`ApiException#isRecalledByOtherMember()`）、`40064010` 消息已被 本机器人 撤回不可重复操作 （`ApiException#isAlreadyRecalledByBot()`）、`50065001` 撤回失败可重试。
- `MediaUploadResponse uploadMedia(String groupOpenid, MediaUploadRequest request)` —— 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）；50 QPS。URL 方式或携带 upload_id 分片合并。
- `MediaUploadResponse uploadBinary(String groupOpenid, int fileType, String fileName, byte[] data)` —— 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）二进制直传方式（≤5MB）。
- `MediaUploadResponse uploadChunked(String groupOpenid, int fileType, String fileName, byte[] data)` —— 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）分片上传方式（大文件推荐）。
- `MediaUploadResponse uploadFile(String groupOpenid, int fileType, Path file)` —— 官方：POST /v2/groups/{group_openid}/files（群聊上传富媒体）本地文件封装：≤5MB 直传，否则分片。

### GroupManageApi — 入口 `client.groupManage()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `GroupInfo getGroupInfo(String groupOpenid)` `+async` —— 官方：GET /v2/groups/{group_openid}/info（获取群基本信息）；30 QPS，白名单开放，未开通报 err_code=11253。
- `Page<GroupAnnouncement> getAnnounces(String groupOpenid, String cursor, Integer limit)` —— 官方：GET /v2/groups/{group_openid}/announces（查询群公告列表）；30 QPS，白名单开放，未开通报 err_code=11253。 返回公告与入群须知的合并列表，按时间倒序；官方说明入群须知仅在首页出现且排在最前， `next_cursor` 为空表示没有更多。`cursor` 首页传 null 或空串，`limit` 默认 10、最大 50。
- `Page<GroupMember> getGroupMembers(String groupOpenid, String cursor)` —— 官方：GET /v2/groups/{group_openid}/members（获取群成员列表）；60 QPM，白名单，单页最多 30。
- `GroupMember getGroupMember(String groupOpenid, String memberOpenid)` `+async` —— 官方：GET /v2/groups/{group_openid}/members/{member_openid}（获取群成员信息）；30 QPM，白名单。
- `String batchRemoveMembers(String groupOpenid, List<String> memberOpenids)` —— 官方：POST /v2/groups/{group_openid}/batch_remove_members（群成员批量移除）；30 QPM，单次最多 20 个；成功返回 "success"。
- `Page<BlacklistEntry> getBlacklistMembers(String groupOpenid, String cursor, Integer limit)` —— 官方：GET /v2/groups/{group_openid}/member_blacklist（群黑名单查询）；30 QPM，limit 默认 20、最大 100。
- `BlacklistOperateResult operateBlacklist(String groupOpenid, BlacklistUserRequest request)` —— 官方：POST /v2/groups/{group_openid}/member_blacklist（群黑名单操作）；60 QPM，返回操作失败列表 fail_openids。
- `MuteSetting getMuteSetting(String groupOpenid)` `+async` —— 官方：GET /v2/groups/{group_openid}/restrict_chat_setting（查询群禁言状态）；30 QPM。
- `void setGroupMute(String groupOpenid, MuteSettingRequest request)` `+async` —— 官方：POST /v2/groups/{group_openid}/restrict_chat_setting（设置群成员禁言）；60 QPM，机器人需群管理员/群主身份。
- `Page<JoinRequest> getJoinRequests(String groupOpenid, String cursor, Integer limit)` —— 官方：GET /v2/groups/{group_openid}/join_request_list（入群申请列表拉取）；30 QPM，需群管理员，limit 默认 20、最大 50。
- `void approveJoinRequest(String groupOpenid, String memberOpenid, JoinApprovalOpRequest request)` `+async` —— 官方：POST /v2/groups/{group_openid}/approval_join_request/{member_openid}（入群申请审批）；60 QPM，无响应体。
- `Page<JoinApprovalStrategy> getJoinApprovalStrategies(String cursor, Integer limit)` —— 官方：GET /v2/groups/join_approval_strategy（查询入群自动审批策略列表）；60 QPM，limit 默认 20、最大 50。
- `StrategyOperateResult createJoinApprovalStrategy(JoinApprovalStrategyRequest request)` —— 官方：POST /v2/groups/join_approval_strategy（创建入群自动审批策略）；60 QPM，最多 20 个策略。
- `StrategyOperateResult updateJoinApprovalStrategy(String strategyId, JoinApprovalStrategyUpdateRequest request)` —— 官方：PATCH /v2/groups/join_approval_strategy/{strategy_id}（修改入群自动审批策略）；60 QPM。
- `void deleteJoinApprovalStrategy(String strategyId)` `+async` —— 官方：DELETE /v2/groups/join_approval_strategy/{strategy_id}（删除入群自动审批策略）；60 QPM，无响应体。
- `void executeJoinApprovalStrategy(String strategyId)` —— 官方：POST /v2/groups/join_approval_strategy/{strategy_id}/execute（执行入群自动审批策略）；60 QPM，异步执行约 10 分钟，无响应体。
- `StrategyWhitelistResult operateJoinApprovalWhitelist(String strategyId, StrategyWhitelistUsersRequest request)` —— 官方：POST /v2/groups/join_approval_strategy/{strategy_id}/whitelist_users（修改入群自动审批策略的白名单号码）；60 QPM，单次最多 10000 个。

### C2CApi — 入口 `client.c2c()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `SendMessageResponse sendMessage(String userOpenid, MessageRequest request)` `+async` —— 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）；100 QPS。完整请求体。 文本与 Markdown 消息可携带自动建议 `suggest_prompt`（最多 3 条、每条最多 20 个汉字）， 见 `cn.meilinkj.qqbot.api.request.SuggestPrompt`。
- `SendMessageResponse sendText(String userOpenid, String content)` —— 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）主动文本消息。
- `SendMessageResponse replyText(String userOpenid, String msgId, String content)` —— 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）被动回复，自动分配递增 msg_seq（同一 msg_id 最多 4 次）。 msgId 来自 C2C_MESSAGE_CREATE 事件的 d.id；传入群消息的 d.id 即为「私聊回复群消息发送者」 （2026-11-17 起支持，要求好友关系，次数与群内回复共用上限）。
- `SendMessageResponse replyMarkdown(String userOpenid, String msgId, String markdown)` —— 官方：POST /v2/users/{user_openid}/messages（发送单聊消息）Markdown（msg_type=2）被动回复， 自动分配递增 msg_seq（同一 msg_id 最多 4 次，60 分钟内有效）。时效与次数规则同 `#replyText`。 `msg_id` / `msg_seq` 与 `msg_type` 无关，官方「Markdown 消息（msg_type=2）」 请求示例本身就带这两个字段，所以 Markdown 属于被动回复， 不消耗主动消息额度 ； 2026-04-23 起单聊自定义 Markdown 能力对所有机器人开放，无需申请模板。 需要打字机效果请改用 `#sendStream`：单聊流式只在 `/stream_messages` 端点支持， 群聊不支持流式参数。
- `SendMessageResponse replyMarkdown(String userOpenid, String msgId, MessageMarkdown markdown)` —— 同上，改用完整 `MessageMarkdown`（模板参数、`force_verify_image_resource` 等）。
- `SendMessageResponse replyMarkdownWithReference(String userOpenid, String msgId, String markdown, String refMsgIdx)` —— Markdown 被动回复并以引用气泡关联原文（官方 `message_reference`，可与 `msg_id` 同时携带）。
- `SendMessageResponse replyMarkdownWithKeyboard(String userOpenid, String msgId, String markdown, Keyboard keyboard)` —— Markdown 被动回复并附带内嵌键盘（按钮回调走 `INTERACTION_CREATE` 事件）。
- `void sendInputNotify(String userOpenid, int seconds)` —— 官方：POST /v2/users/{user_openid}/messages（发送单聊消息 input_notify 能力，msg_type=6），展示 seconds 秒（1~60）。
- `SendMessageResponse sendWakeupText(String userOpenid, String content)` —— 官方：POST /v2/users/{user_openid}/messages（发送单聊消息 is_wakeup=true 互动召回），与被动回复参数互斥。
- `StreamMessageResponse sendStream(String userOpenid, StreamMessageRequest request)` `+async` —— 官方：POST /v2/users/{user_openid}/stream_messages（流式发送单聊消息）；50 QPS。 首片不传 stream_msg_id，响应里的 id 即 stream_msg_id，后续分片携带它并把 index 递增；结束时把 input_state 置 10。 2026-12-18 起可携带自动建议 `suggest_prompt`（最多 3 条、每条最多 20 个汉字），官方要求只在 input_state=20（消息发送完成）的分片上带，且带建议时正文发完后不能再发 input_state=10， 见 `cn.meilinkj.qqbot.api.request.StreamMessageRequest#finishWithSuggest(String...)`。 常见错误码：40007（replace 模式下改动了已下发前缀）、50002（频率限制）。
- `UserInfo getUserInfo(String userOpenid)` `+async` —— 官方：GET /v2/users/{user_openid}/info（获取用户基本信息）；10 QPS。 用户与机器人无好友关系时返回 err_code=40184001。
- `SendMessageResponse sendImageByUrl(String userOpenid, String imageUrl)` —— 官方：POST files + POST messages（上传单聊富媒体并发送图片消息，file_type=1）一步完成。
- `void recall(String userOpenid, String messageId)` `+async` —— 官方：DELETE /v2/users/{user_openid}/messages/{message_id}（撤回单聊消息）；仅支持 2 分钟内。
- `MediaUploadResponse uploadMedia(String userOpenid, MediaUploadRequest request)` —— 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）；50 QPS，文件仅能发送到单聊。
- `MediaUploadResponse uploadBinary(String userOpenid, int fileType, String fileName, byte[] data)` —— 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）二进制直传方式（≤5MB）。
- `MediaUploadResponse uploadChunked(String userOpenid, int fileType, String fileName, byte[] data)` —— 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）分片上传方式（大文件推荐）。
- `MediaUploadResponse uploadFile(String userOpenid, int fileType, Path file)` —— 官方：POST /v2/users/{user_openid}/files（单聊上传富媒体）本地文件封装：≤5MB 直传，否则分片。

### ChannelApi — 入口 `client.channel()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `Message sendMessage(String channelId, ChannelMessageRequest request)` `+async` —— 官方：POST /channels/{channel_id}/messages（发表频道发言）；每子频道 5 条/秒，msg_id 被动回复 5 分钟内有效（无 msg_seq）。
- `Message sendImageFile(String channelId, String fileName, byte[] imageData, ChannelMessageRequest request)` —— 官方：POST /channels/{channel_id}/messages 的 multipart/form-data 形态，用专有参数 `file_image` 直传图片文件。 官方要求 content、embed、ark、image/file_image、markdown 至少有一个字段，否则无法下发消息； `request` 中的对象/数组字段（如 ark、markdown、message_reference）会按官方约定序列化为 JSON 字符串表单字段。
- `void recall(String channelId, String messageId, boolean hideTip)` —— 官方：DELETE /channels/{channel_id}/messages/{message_id}?hidetip=（撤回频道消息，私域机器人）；hideTip=true 隐藏撤回提示小灰条。
- `Dms createDms(String recipientId, String sourceGuildId)` —— 官方：POST /users/@me/dms（创建私信会话）。recipientId 为接收者用户 ID，sourceGuildId 为来源频道 ID。
- `Message sendDms(String dmsGuildId, ChannelMessageRequest request)` —— 官方：POST /dms/{guild_id}/messages（发送私信消息），dmsGuildId 来自 createDms 返回的 guild_id。
- `void recallDms(String dmsGuildId, String messageId, boolean hideTip)` —— 官方：DELETE /dms/{guild_id}/messages/{message_id}?hidetip=（撤回私信消息）。

### ChannelManageApi — 入口 `client.channelManage()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `Guild getGuild(String guildId)` `+async` —— 官方：GET /guilds/{guild_id}（获取频道详情）；50 QPS。
- `List<Channel> getChannels(String guildId)` —— 官方：GET /guilds/{guild_id}/channels（获取子频道列表）；50 QPS，官方本页无分页参数，一次返回全部。
- `Channel createChannel(String guildId, ChannelCreateRequest request)` `+async` —— 官方：POST /guilds/{guild_id}/channels（创建子频道）；50 QPS，需管理员权限（私域接口），成功触发 CHANNEL_CREATE。
- `Channel getChannel(String channelId)` `+async` —— 官方：GET /channels/{channel_id}（获取子频道详情）；50 QPS。
- `Channel updateChannel(String channelId, ChannelUpdateRequest request)` `+async` —— 官方：PATCH /channels/{channel_id}（修改子频道）；50 QPS，需管理员权限，局部更新（仅 name/position/parent_id/private_type/speak_permission）， 成功触发 CHANNEL_UPDATE。调整排序与移动到其它分组同样走本接口。
- `void deleteChannel(String channelId)` `+async` —— 官方：DELETE /channels/{channel_id}（删除子频道）；50 QPS，需管理员权限，无响应体，删除不可恢复，成功触发 CHANNEL_DELETE。

### GuildMemberApi — 入口 `client.guildMember()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `Integer getChannelOnlineNums(String channelId)` `+async` —— 官方：GET /channels/{channel_id}/online_nums（获取子频道在线成员数，音视频/直播子频道可用）。 官方说明成功返回空对象、示例含 online_nums 字段，故响应无该字段时返回 null。
- `List<Member> getGuildMembers(String guildId)` `+async` —— 官方：GET /guilds/{guild_id}/members（获取频道成员列表）首页（after=0，limit 用服务端默认值）。
- `List<Member> getGuildMembers(String guildId, String after, Integer limit)` `+async` —— 官方：GET /guilds/{guild_id}/members（获取频道成员列表），after 游标分页、响应为 Member 数组根。
- `Page<Member> getGuildRoleMembers(String guildId, String roleId)` —— 官方：GET /guilds/{guild_id}/roles/{role_id}/members（获取频道身份组成员列表）首页（start_index=0）。
- `Page<Member> getGuildRoleMembers(String guildId, String roleId, String startIndex, Integer limit)` —— 官方：GET /guilds/{guild_id}/roles/{role_id}/members（获取频道身份组成员列表），start_index/next 游标分页。 下一页游标取 `Page#getNextCursor()`（响应 next 字段）回填 startIndex；特定管理身份组下的成员可能一次性全部返回。
- `Member getGuildMember(String guildId, String userId)` `+async` —— 官方：GET /guilds/{guild_id}/members/{user_id}（获取频道成员详情）。
- `void deleteGuildMember(String guildId, String userId)` —— 官方：DELETE /guilds/{guild_id}/members/{user_id}（删除频道成员）不带请求体，成功 204 无响应体。
- `void deleteGuildMember(String guildId, String userId, GuildMemberDeleteRequest request)` —— 官方：DELETE /guilds/{guild_id}/members/{user_id}（删除频道成员），成功 204 无响应体，操作成功触发「频道成员删除事件」。 需 token 对应用户具备踢人权限（机器人需被添加为管理员）；无法移除身份为管理员的成员。
### GuildRoleApi — 入口 `client.guildRole()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `GuildRoles getGuildRoles(String guildId)` `+async` —— 官方：GET /guilds/{guild_id}/roles（获取频道身份组列表），一次返回全部，无分页参数。
- `RoleCreateResult createGuildRole(String guildId, GuildRoleRequest request)` `+async` —— 官方：POST /guilds/{guild_id}/roles（创建频道身份组）。 name/color/hoist 均非必填但至少传一个，默认为空或 0；color 为 ARGB HEX 转十进制的数值。
- `RoleUpdateResult updateGuildRole(String guildId, String roleId, GuildRoleRequest request)` —— 官方：PATCH /guilds/{guild_id}/roles/{role_id}（修改频道身份组）。 只修改传入的字段，不传的字段默认不修改，至少要传一个参数。
- `void deleteGuildRole(String guildId, String roleId)` `+async` —— 官方：DELETE /guilds/{guild_id}/roles/{role_id}（删除频道身份组），无请求体，成功 204 无响应体。
- `void addRoleMember(String guildId, String userId, String roleId)` —— 官方：PUT /guilds/{guild_id}/members/{user_id}/roles/{role_id}（创建频道身份组成员）不带 channel，成功 204。
- `void addRoleMember(String guildId, String userId, String roleId, GuildMemberRoleRequest request)` —— 官方：PUT /guilds/{guild_id}/members/{user_id}/roles/{role_id}（给用户增加身份组），成功 204 无响应体。
- `void removeRoleMember(String guildId, String userId, String roleId)` —— 官方：DELETE /guilds/{guild_id}/members/{user_id}/roles/{role_id}（移除用户身份组）不带 channel，成功 204。
- `void removeRoleMember(String guildId, String userId, String roleId, GuildMemberRoleRequest request)` —— 官方：DELETE /guilds/{guild_id}/members/{user_id}/roles/{role_id}（给用户移除身份组），成功 204 无响应体。
### ChannelPermissionApi — 入口 `client.channelPermission()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `ChannelPermissions getUserPermissions(String channelId, String userId)` `+async` —— 官方：GET /channels/{channel_id}/members/{user_id}/permissions（获取子频道用户权限）。
- `void updateUserPermissions(String channelId, String userId, ChannelPermissionUpdateRequest request)` —— 官方：PUT /channels/{channel_id}/members/{user_id}/permissions（修改子频道用户权限），成功 204 无响应体。
- `ChannelPermissions getRolePermissions(String channelId, String roleId)` `+async` —— 官方：GET /channels/{channel_id}/roles/{role_id}/permissions（获取子频道身份组权限）。
- `void updateRolePermissions(String channelId, String roleId, ChannelPermissionUpdateRequest request)` —— 官方：PUT /channels/{channel_id}/roles/{role_id}/permissions（修改子频道身份组权限），成功 204 无响应体。 add/remove 位图语义与用户权限修改一致。

### GuildSpeakApi — 入口 `client.guildSpeak()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `GuildMessageSetting getMessageSetting(String guildId)` `+async` —— 官方：GET /guilds/{guild_id}/message/setting（获取频道消息频率的设置详情），用于获取机器人在频道内的消息频率设置。
- `void muteAll(String guildId, GuildMuteRequest request)` `+async` —— 官方：PATCH /guilds/{guild_id}/mute（频道全员禁言），将频道的全体成员（非管理员）禁言；成功 204 无响应体。 需 token 对应用户具备管理员权限，如果是机器人要求被添加为管理员。 请求体不得带 `user_ids`（带了即为批量禁言语义，请用 `#muteMembers`）； 解除全员禁言传 `GuildMuteRequest#unmute()`。
- `void muteMember(String guildId, String userId, GuildMuteRequest request)` `+async` —— 官方：PATCH /guilds/{guild_id}/members/{user_id}/mute（频道指定成员禁言），禁言频道下的成员 user_id；成功 204 无响应体。 需 token 对应用户具备管理员权限，如果是机器人要求被添加为管理员。 请求体字段与全员禁言完全一致（mute_end_timestamp / mute_seconds，二选一，同赋值以 mute_end_timestamp 为准）； 解除指定成员禁言传 `GuildMuteRequest#unmute()`。
- `GuildMuteResult muteMembers(String guildId, GuildMuteRequest request)` `+async` —— 官方：PATCH /guilds/{guild_id}/mute（频道批量成员禁言），将频道的指定批量成员（非管理员）禁言； 与全员禁言同路径，靠请求体中的 `user_ids` 区分。需 token 对应机器人被添加为管理员。 成功返回 HTTP 200 及设置成功的成员 `user_ids`（官方示例可能只回显部分 id）； 批量解除禁言同样把时长字段传字符串 `"0"` 并带上需解除的成员 `user_ids`。官方未标注批量数量上限。
### AnnouncementApi — 入口 `client.announcement()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `GuildAnnouncement createAnnouncement(String guildId, GuildAnnouncementRequest request)` `+async` —— 官方：POST /guilds/{guild_id}/announces（创建频道公告），创建频道全局公告。官方 2026-12-18 起该接口已下线，说明仅作历史资料。 `message_id` 有值则优选将某条消息设置为成员公告（此时 channel_id 必填）； 推荐子频道类型公告请将 message_id 置空并设置 announces_type 与 recommend_channels，会一次全部替换推荐子频道列表。
- `void deleteAnnouncement(String guildId, String messageId)` `+async` —— 官方：DELETE /guilds/{guild_id}/announces/{message_id}（删除频道公告），删除指定 message_id 的全局公告；成功 204 无响应体。 官方 2026-12-18 起该接口已下线，说明仅作历史资料。 message_id 有值时官方会校验其合法性；若不校验 message_id（例如删除推荐子频道类型的公告），请传哨兵值 `all`， 可直接使用 `#deleteRecommendChannelAnnouncements(String)`。
- `void deleteRecommendChannelAnnouncements(String guildId)` `+async` —— 官方：DELETE /guilds/{guild_id}/announces/all —— 删除推荐子频道类型的频道公告（message_id 传 all）。

### PinApi — 入口 `client.pin()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `PinsMessage addPin(String channelId, String messageId)` `+async` —— 官方：PUT /channels/{channel_id}/pins/{message_id}（添加精华消息），添加子频道内的精华消息；无请求体。 官方约束：单个子频道最多 20 条精华消息，只有可见的消息才能被设置为精华消息。 返回的 `message_ids` 为本次请求后子频道内全部精华消息 id。
- `void removePin(String channelId, String messageId)` `+async` —— 官方：DELETE /channels/{channel_id}/pins/{message_id}（删除精华消息），删除指定 message_id 的精华消息；成功 204 无响应体。 删除子频道内全部精华消息请传哨兵值 `all`，或用 `#removeAllPins(String)`。
- `void removeAllPins(String channelId)` `+async` —— 官方：DELETE /channels/{channel_id}/pins/all —— 删除子频道内全部精华消息（message_id 传 all）。
- `PinsMessage getPins(String channelId)` `+async` —— 官方：GET /channels/{channel_id}/pins（获取精华消息），无分页参数，一次返回子频道内全部精华消息（最多 20 条）。

### ReactionApi — 入口 `client.reaction()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `void addReaction(String channelId, String messageId, int type, String emojiId)` `+async` —— 官方：PUT /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（机器人发表表情表态）， 对消息进行表情表态；参数全部在路径中，无请求体，成功返回 HTTP 204（无响应体）。仅限频道场景。
- `void removeReaction(String channelId, String messageId, int type, String emojiId)` `+async` —— 官方：DELETE /channels/{channel_id}/messages/{message_id}/reactions/{type}/{id}（删除机器人发表的表情表态）， 删除自己对消息的表情表态；成功返回 HTTP 204（无响应体）。注意只能删除「自己」发表的表态。

### ScheduleApi — 入口 `client.schedule()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `List<Schedule> getSchedules(String channelId, Long since)` `+async` —— 官方：GET /channels/{channel_id}/schedules（获取频道日程列表）。 若带 `since`（ 毫秒 时间戳，官方无 start_time 参数）返回结束时间在 since 之后的日程；不带默认返回当天日程。 官方本页未标注分页参数（无 cookie/is_end）。
- `List<Schedule> getSchedules(String channelId)` `+async` —— 官方：GET /channels/{channel_id}/schedules（获取当天日程列表），不带 since 的重载。
- `Schedule getSchedule(String channelId, String scheduleId)` `+async` —— 官方：GET /channels/{channel_id}/schedules/{schedule_id}（获取日程详情）。
- `Schedule createSchedule(String channelId, ScheduleRequest schedule)` `+async` —— 官方：POST /channels/{channel_id}/schedules（创建日程），请求体外层包装 `schedule` 字段（对象不带 id）； 频控：单管理员 10 次/天、单频道 100 次/天；需「管理频道」权限，机器人需设置为管理员。
- `Schedule updateSchedule(String channelId, String scheduleId, ScheduleRequest schedule)` `+async` —— 官方：PATCH /channels/{channel_id}/schedules/{schedule_id}（修改日程），请求体同样外层包装 schedule 字段（不带 id）； 需「管理频道」权限，机器人需设置为管理员。
- `void deleteSchedule(String channelId, String scheduleId)` `+async` —— 官方：DELETE /channels/{channel_id}/schedules/{schedule_id}（删除日程），无响应体，成功返回 HTTP 204；需「管理频道」权限。

### ChannelAudioApi — 入口 `client.channelAudio()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `void audioControl(String channelId, AudioControl control)` `+async` —— 官方：POST /channels/{channel_id}/audio（音频控制），请求体为 AudioControl 对象 （audio_url/text 仅 status=0 开始播放时传）；成功返回空对象 {}。
- `void putMic(String channelId)` `+async` —— 官方：PUT /channels/{channel_id}/mic（机器人上麦），官方示例请求体为空对象 {}；成功返回空对象 {}。 仅 url 参数 channel_id，无其他参数。
- `void deleteMic(String channelId)` `+async` —— 官方：DELETE /channels/{channel_id}/mic（机器人下麦），官方示例请求体与响应体均为空对象 {}。 注意与「删除日程/帖子」不同：本端点官方响应为空对象而非 HTTP 204，故显式携带 {} 请求体调用。

### ThreadApi — 入口 `client.thread()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `ThreadListResponse getThreads(String channelId)` `+async` —— 官方：GET /channels/{channel_id}/threads（获取帖子列表）。 分页语义（官方原文）：响应仅带 `is_finish`（0 否 / 1 是）标识是否拉取完毕， 官方本页无 cookie、无游标等续拉参数 （未说明如何续拉），故本方法一次请求返回原始响应； 列表项 content 字段为 RichText 结构的 JSON 字符串，见 `Thread` 与 `ThreadInfo`。
- `Thread getThread(String channelId, String threadId)` `+async` —— 官方：GET /channels/{channel_id}/threads/{thread_id}（获取帖子详情），响应外层包装 thread 字段（ThreadInfo 类型标注，官方示例实际带 Thread 外层结构）。
- `ThreadPublishResponse publishThread(String channelId, ThreadPublishRequest request)` `+async` —— 官方：PUT /channels/{channel_id}/threads（发表帖子），请求体仅 title/content/format（format 1 文本 / 2 HTML / 3 Markdown / 4 JSON）； 创建成功后返回异步任务 ID（task_id）与秒级 create_time，最终结果经 FORUM_PUBLISH_AUDIT_RESULT 审核事件确认。
- `void deleteThread(String channelId, String threadId)` `+async` —— 官方：DELETE /channels/{channel_id}/threads/{thread_id}（删除帖子），无响应体，成功返回 HTTP 204。

### ApiPermissionApi — 入口 `client.apiPermission()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `List<APIPermission> getApiPermissions(String guildId)` —— 官方：GET /guilds/{guild_id}/api_permission（获取机器人在频道可用权限列表）。 官方本页未给出频控与额外参数说明，返回 APIPermission 对象列表（响应体 apis 字段）。
- `APIPermissionDemand createApiPermissionDemand(String guildId, ApiPermissionDemandRequest request)` `+async` —— 官方：POST /guilds/{guild_id}/api_permission/demand（发送机器人在频道接口权限的授权链接）。 官方频控：每天只能在一个频道内发 3 条（默认值）频道权限授权链接。 注意：接口成功仅表示授权链接已发出，最终授权需频道管理员在客户端点击链接确认。

### MenuApi — 入口 `client.menu()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `MenuResponse getMenu()` `+async` —— 官方：GET /v2/menu（查询全局自定义菜单）；30 QPM。 未设置过菜单时 `MenuResponse#getMenu()` 为空。
- `VersionResponse setMenu(Menu menu)` `+async` —— 官方：PUT /v2/menu（修改全局自定义菜单）；5 QPM，传入后覆盖原有完整菜单配置（最多 10 个菜单项）。 常见错误码：40030008（URL 非 https）、40030013（数量超限）、40030014（type 非法）、40030016（必填缺失）、40030020（内容安全风险）。
### PanelApi — 入口 `client.panel()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `Page<PanelRecord> getPanels(String scope, String cursor, Integer limit)` —— 官方：GET /v2/panels（查询指令面板列表）；30 QPM，按设置时间倒序。 scope 必填，可选 c2c / group / channel / dm；limit 默认 20、最大 50；返回 Page 的 nextCursor 为空串表示已到最后一页。
- `Page<PanelRecord> getPanels(String scope)` —— 官方：GET /v2/panels（查询指令面板列表）首页。
- `String createPanel(PanelCreateRequest request)` `+async` —— 官方：POST /v2/panels（创建指令面板）；10 QPM，一个机器人最多 20 个面板。 常见错误码：40030011（scope 非法）、40030012（target_type 非法）、40030013（数量超限）、40030015（元素类型非法）。
- `PanelRecord getPanel(String panelId)` `+async` —— 官方：GET /v2/panels/{panel_id}（查询指令面板详情）；30 QPM。 specific 面板会附带关联的 user_openids / group_openids（最多 1000 条）。
- `VersionResponse updatePanel(String panelId, Panel panel)` `+async` —— 官方：PUT /v2/panels/{panel_id}（修改指令面板）；10 QPM。 覆盖面板元素列表与备注，不影响已关联的用户 / 群列表。
- `void deletePanel(String panelId)` `+async` —— 官方：DELETE /v2/panels/{panel_id}（删除指令面板）；10 QPM，删除后该面板不再对任何用户或群生效，响应无 body。
- `void updatePanelTarget(String panelId, PanelTargetRequest request)` `+async` —— 官方：PUT /v2/panels/{panel_id}/target（修改指令面板关联对象）；60 QPM，单次最多 20 个 openid，响应无 body。 仅 target_type=specific 的面板可操作（全局面板返回 err_code=40030021），channel / dm 场景返回 40030018。

### InteractionApi — 入口 `client.interaction()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `void respond(String interactionId, int code)` `+async` —— 官方：PUT /interactions/{interaction_id}（互动事件响应）；50 QPS，同一 id 仅能回应一次，code 取值 0~5（见 CODE_* 常量）。
- `void respondSuccess(String interactionId)` —— 官方：PUT /interactions/{interaction_id}（互动事件响应）code=0 回应成功。

### MaterialApi — 入口 `client.material()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `MaterialPrepareResponse prepare(MaterialPrepareRequest request)` `+async` —— 官方：POST /v2/media-images/prepare（申请图片上传）。 file_name / file_size / content_type / md5 / sha1 官方均为必填。
- `String putImage(String presignedUrl, byte[] data, String contentType)` `+async` —— 官方：PUT <presigned_url>（直传图片二进制），不带鉴权头。
- `MaterialCompleteResponse complete(String uploadId, String md5)` `+async` —— 官方：POST /v2/media-images/complete（完成图片上传）。
- `MaterialImageListResponse listImages(String cursor)` `+async` —— 官方：GET /v2/media-images?cursor=（查询有效图片），按上传时间倒序。
- `MaterialImageListResponse listImages()` `+async` —— 官方：GET /v2/media-images（查询有效图片首页）重载。
- `void deleteImage(String imageId)` `+async` —— 官方：DELETE /v2/media-images/{image_id}/delete（删除图片），释放数量配额。 删除后引用链接立即失效（40035009），已发送消息不受影响；不存在的 image_id 返回 40035008。
- `MaterialCompleteResponse uploadImage(String fileName, byte[] data)` `+async` —— 三步编排：prepare → PUT 直传 → complete，一次完成上传并拿到 Markdown 引用链接。 本地按官方口径计算 md5/sha1 与校验 10MB 上限，content_type 由文件名扩展名推出。
- `String markdownImage(String description, Integer widthPx, Integer heightPx, String url)` —— 拼 Markdown 图片引用：官方语法 `![说明 #宽px #高px](url)`，宽高可选， url 既可填 `qqbot-media://image/v1/ ` 也可填公网图片地址（官方支持混用）。
- `String contentTypeOf(String fileName)` —— 按官方支持格式由扩展名推出 content_type，扩展名与声明不一致平台返回 40035001。

### GatewayInfoApi — 入口 `client.gatewayInfo()`

（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）

- `GatewayInfo getGateway()` `+async` —— 官方：GET /gateway（获取通用 WSS 接入点）；2 QPM / 10 QPM burst。 通过返回的 url 可建立 WebSocket 长连接。
- `GatewayBotInfo getGatewayBot()` `+async` —— 官方：GET /gateway/bot（获取带分片 WSS 接入点）。 除接入地址外还返回平台建议的分片数与 Session 创建配额，多分片部署前先查它确定 numShards。

## 二、请求体与内嵌结构

### ApiPermissionDemandRequest
工厂：`of(String channelId, String path, String method)`
字段：`channel_id`: String、`api_identify`: APIPermissionDemandIdentify、`desc`: String

### AudioControl
工厂：`play(String audioUrl, String text)`；`pause()`；`resume()`；`stop()`
字段：`audio_url`: String、`text`: String、`status`: Integer

### BlacklistUserRequest
工厂：`add(List<String> memberOpenids)`；`remove(List<String> memberOpenids)`
字段：`op`: String、`member_openids`: List<String>

### ChannelCreateRequest
工厂：`text(String name)`；`voice(String name)`；`category(String name, int position)`
字段：`name`: String、`type`: Integer、`sub_type`: Integer、`position`: Integer、`parent_id`: String、`private_type`: Integer、`private_user_ids`: List<String>、`speak_permission`: Integer、`application_id`: String

### ChannelMessageRequest
工厂：`text(String content)`；`image(String imageUrl)`
字段：`content`: String、`embed`: MessageEmbed、`ark`: MessageArk、`image`: String、`msg_id`: String、`event_id`: String、`markdown`: ChannelMarkdown、`message_reference`: MessageReference

### ChannelPermissionUpdateRequest
工厂：`of(String add, String remove)`
字段：`add`: String、`remove`: String

### ChannelUpdateRequest
工厂：`rename(String name)`；`move(Integer position, String parentId)`
字段：`name`: String、`position`: Integer、`parent_id`: String、`private_type`: Integer、`speak_permission`: Integer

### GuildAnnouncementRequest
工厂：`message(String channelId, String messageId)`；`recommendChannels(Integer announcesType, List<RecommendChannel> recommendChannels)`
字段：`message_id`: String、`channel_id`: String、`announces_type`: Integer、`recommend_channels`: List<RecommendChannel>、`channel_id`: String、`introduce`: String

### GuildMemberDeleteRequest
工厂：`of(Boolean addBlacklist, Integer deleteHistoryMsgDays)`
字段：`add_blacklist`: Boolean、`delete_history_msg_days`: Integer

### GuildMemberRoleRequest
工厂：`ofChannel(String channelId)`
字段：`channel`: ChannelRef、`id`: String

### GuildMuteRequest
工厂：`muteSeconds(String seconds)`；`muteUntil(String endTimestamp)`；`unmute()`
字段：`mute_end_timestamp`: String、`mute_seconds`: String、`user_ids`: List<String>

### GuildRoleRequest
工厂：`of(String name, Long color, Integer hoist)`
字段：`name`: String、`color`: Long、`hoist`: Integer

### InputNotify
工厂：`typing(int seconds)`
字段：`input_type`: Integer、`input_second`: Integer

### JoinApprovalOpRequest
工厂：`approve(String joinRequestId)`；`decline(String joinRequestId, String rejectReason, boolean addToBlacklist)`
字段：`op`: String、`join_request_id`: String、`reject_reason`: String、`add_to_member_blacklist`: Boolean

### JoinApprovalStrategyRequest
工厂：`ofGroupOpenids(List<String> groupOpenids)`；`ofGroupIds(List<String> groupIds)`
字段：`group_openids`: List<String>、`group_ids`: List<String>、`is_enable`: String、`expire_at`: String、`remark`: String

### JoinApprovalStrategyUpdateRequest
字段：`is_enable`: String、`expire_at`: String、`group_action`: StrategyGroupAction、`remark`: String

### Keyboard
工厂：`ofTemplate(String id)`；`ofRows(List<Row> rows)`
字段：`id`: String、`content`: Content、`rows`: List<Row>、`buttons`: List<Button>、`id`: String、`render_data`: RenderData、`action`: Action、`group_id`: String、`label`: String、`visited_label`: String、`style`: Integer、`type`: Integer、`permission`: Permission、`data`: String、`click_limit`: Integer、`unsupport_tips`: String、`enter`: Boolean、`reply`: Boolean、`anchor`: Integer、`modal`: Modal、`type`: Integer、`specify_user_ids`: List<String>、`specify_role_ids`: List<String>、`content`: String、`confirm_text`: String、`cancel_text`: String

### MaterialCompleteRequest
字段：`upload_id`: String、`md5`: String

### MaterialPrepareRequest
字段：`file_name`: String、`file_size`: Long、`content_type`: String、`md5`: String、`sha1`: String

### MediaInfo
工厂：`of(String fileInfo)`
字段：`file_info`: String

### MediaUploadRequest
工厂：`ofUrl(int fileType, String url)`
字段：`file_type`: Integer、`url`: String、`srv_send_msg`: Boolean、`upload_id`: String、`file_name`: String、`file_data`: String

### Menu
工厂：`of(List<MenuItem> items)`；`of(MenuItem... items)`
字段：`items`: List<MenuItem>

### MenuItem
工厂：`sendMessage(String name, String content)`；`link(String name, String url)`；`submenu(String name, List<SubMenuItem> items)`；`submenu(String name, SubMenuItem... items)`；`toggle(String name, String switchId, boolean defaultOn)`
字段：`name`: String、`type`: String、`sub_menu_items`: List<SubMenuItem>、`send_message`: String、`link`: String、`switch`: MenuSwitch

### MenuSwitch
工厂：`of(String switchId, boolean defaultOn)`
字段：`switch_id`: String、`default`: Boolean

### MenuUpdateRequest
工厂：`of(Menu menu)`
字段：`menu`: Menu

### MessageCard
工厂：`tuwen(String title, String description, String url, String picUrl)`
字段：`type`: String、`content`: Map<String, String>

### MessageMarkdown
工厂：`ofContent(String content)`
字段：`template_id`: Integer、`content`: String、`custom_template_id`: String、`params`: List<Param>、`force_verify_image_resource`: Boolean、`key`: String、`values`: List<String>

### MessageRequest
工厂：`text(String content)`；`markdown(MessageMarkdown markdown)`；`media(String fileInfo)`；`card(MessageCard card)`
字段：`msg_type`: Integer、`content`: String、`markdown`: MessageMarkdown、`keyboard`: Keyboard、`msg_id`: String、`event_id`: String、`msg_seq`: Integer、`media`: MediaInfo、`message_reference`: V2MessageReference、`card`: MessageCard、`is_wakeup`: Boolean、`input_notify`: InputNotify、`suggest_prompt`: List<SuggestPrompt>

### MuteSettingRequest
工厂：`muteTo(String memberOpenid, String muteExpireAt)`；`unmute(String memberOpenid)`
字段：`members`: List<MemberOp>、`op`: String、`member_openid`: String、`mute_expire_at`: String

### Panel
工厂：`of(List<PanelItem> items)`；`of(PanelItem... items)`
字段：`items`: List<PanelItem>、`remark`: String、`version`: Integer

### PanelCreateRequest
工厂：`global(String scope, Panel panel)`；`forUsers(Panel panel, List<String> userOpenids)`；`forGroups(Panel panel, List<String> groupOpenids)`
字段：`scope`: String、`target_type`: String、`user_openids`: List<String>、`group_openids`: List<String>、`panel`: Panel

### PanelItem
工厂：`command(String name, String desc)`；`link(String name, String url)`
字段：`name`: String、`desc`: String、`type`: String、`only_admin`: Boolean、`link`: String

### PanelTargetRequest
工厂：`addUsers(String... userOpenids)`；`addUsers(List<String> userOpenids)`；`delUsers(List<String> userOpenids)`；`addGroups(String... groupOpenids)`；`addGroups(List<String> groupOpenids)`；`delGroups(List<String> groupOpenids)`
字段：`op`: String、`user_openids`: List<String>、`group_openids`: List<String>

### PanelUpdateRequest
工厂：`of(Panel panel)`
字段：`panel`: Panel

### ScheduleRequest
工厂：`of(String name, long startTimestampMs, long endTimestampMs)`
字段：`name`: String、`description`: String、`start_timestamp`: String、`end_timestamp`: String、`jump_channel_id`: String、`remind_type`: String

### StrategyGroupAction
工厂：`addOpenids(List<String> groupOpenids)`；`removeOpenids(List<String> groupOpenids)`；`addGroupIds(List<String> groupIds)`；`removeGroupIds(List<String> groupIds)`
字段：`op`: String、`group_openids`: List<String>、`group_ids`: List<String>

### StrategyWhitelistUsersRequest
工厂：`add(List<String> qqNumbers)`；`remove(List<String> qqNumbers)`
字段：`op`: String、`whitelist_users`: List<String>

### StreamMessageRequest
工厂：`appendText(String msgId, String contentRaw)`；`replaceMarkdown(String msgId, String fullContent)`
字段：`input_mode`: String、`input_state`: Integer、`index`: Integer、`content_type`: String、`content_raw`: String、`event_id`: String、`msg_id`: String、`stream_msg_id`: String、`msg_seq`: Integer、`is_wakeup`: Boolean、`suggest_prompt`: List<SuggestPrompt>

### SubMenuItem
工厂：`sendMessage(String name, String content)`；`link(String name, String url)`
字段：`name`: String、`type`: String、`send_message`: String、`link`: String

### SuggestPrompt
工厂：`of(String text)`
字段：`text`: String

### ThreadPublishRequest
工厂：`of(String title, String content, int format)`
字段：`title`: String、`content`: String、`format`: Integer

### UploadPartFinishRequest
字段：`upload_id`: String、`part_index`: Integer、`block_size`: String、`md5`: String

### UploadPrepareRequest
字段：`file_type`: Integer、`file_size`: String、`file_name`: String、`md5`: String、`sha1`: String、`md510m`: String

### V2MessageReference
工厂：`of(String messageId)`
字段：`message_id`: String

## 三、事件总线：订阅、拦截、句柄、统计

### QQBotEventBus

- `<E extends BotEvent> QQBotListenerBuilder<E> on(Class<E> type)` —— 按事件类型登记处理器，后续用 `order`/`partitionKey` 调整。
- `QQBotListenerBuilder<BotEvent> on(Class<? extends BotEvent>... types)` —— 一条登记订阅多个事件类型（重复类型自动去重；一条事件对一次登记最多命中一次）。
- `<E extends BotEvent> QQBotInterceptorBuilder<E> intercept(Class<E> type)` —— 登记拦截器：在全部处理器之前执行。
- `QQBotInterceptorBuilder<BotEvent> intercept(Class<? extends BotEvent>... types)`
- `QQBotHandle onRaw(String eventName, Consumer<JsonNode> consumer)` —— 按官方事件名登记原始监听。
- `QQBotHandle onRaw(String eventName, int order, Consumer<JsonNode> consumer)` —— 按官方事件名登记原始监听并指定顺序。
- `QQBotScope scope(String pluginId)` —— 开一个插件作用域：登记项归属该插件，可整体撤销。
- `QQBotScope scope(String pluginId, int defaultOrder)` —— 开一个带默认顺序的插件作用域：作用域内未显式指定 `order` 的登记 继承 `defaultOrder`（插件的 `order()` 即由此进入拦截链与处理器链）。
- `List<QQBotHandle> handles()` —— 全部登记（拦截器在前，各自按顺序排列）。
- `List<QQBotHandle> handles(String owner)` —— 指定归属插件的登记。
- `Stats stats()` —— 分发与队列计数快照。
- `String describe()` —— 多行文本快照，启动日志与排查用。
- `void bindBot(QQBot bot)` —— 绑定实例（由 `QQBot` 构造时调用），事件用它标识来源机器人。
- `QQBot bot()` —— 本总线归属的机器人实例；未绑定时为 null。
- `QQBotDedupe dedupe()` —— 内置去重拦截器。
- `boolean isPassive()` —— 备机模式：只丢业务事件，网关生命周期不受影响。
- `void setPassive(boolean passive)`
- `void dispatch(Payload payload)` —— 分发网关 Dispatch（op=0）事件。本方法在网关读线程上执行，任何异常都必须在这里止住。
- `void dispatch(BotEvent event)` —— 直接分发一个已构造好的事件（测试与自建事件用）。
- `void shutdown()` —— 停止接收新事件，等在队事件跑完；超过 3000 毫秒没跑完的计入丢弃。
- `void close()`

### QQBotListenerBuilder

- `QQBotListenerBuilder<E> order(int order)` —— 执行顺序：数字小的先执行；同数字按登记先后。插件内登记默认继承插件 order，其余为 0。
- `QQBotListenerBuilder<E> partitionKey(Function<? super E, ?> extractor)` —— 自定义分区键：返回值相同的事件排在同一通道内严格串行（如按群 openid）。
- `QQBotListenerBuilder<E> partitionByConversation()` —— 按会话串行：群取 groupOpenid、频道取 guildId、子频道取 channelId，取不到则不约束顺序。
- `QQBotHandle register(QQBotEventHandler<? super E> listener)` —— 完成登记，返回可开关/撤销的句柄。

### QQBotInterceptorBuilder

- `QQBotInterceptorBuilder<E> order(int order)` —— 拦截器之间的顺序：数字小的先判定。插件内登记默认继承插件 order，其余为 0。
- `QQBotInterceptorBuilder<E> failClosed(boolean failClosed)` —— 拦截器自身抛异常或待决超时时按"拦下"处理，权限/黑名单类建议开启。默认放行。
- `QQBotInterceptorBuilder<E> partitionKey(Function<? super E, ?> extractor)` —— 拦截器决定分区归属：同一分区键的事件严格串行， 后到的事件会排队等到前一条的待决判定出结论后再分发。
- `QQBotInterceptorBuilder<E> partitionByConversation()` —— 按会话串行（同 `QQBotListenerBuilder#partitionByConversation()`）。
- `QQBotHandle register(QQBotEventInterceptor<? super E> interceptor)` —— 完成登记，返回可开关/撤销的句柄。

### QQBotHandle

- `String id()` —— 登记 id。
- `String owner()` —— 归属插件 id；总线直接登记时为 `global`。
- `int order()` —— 执行顺序，数字小的先执行。
- `String eventTypes()` —— 订阅的事件类型（登记顺序保留，重复类型已去重）。
- `boolean isEnabled()` —— 是否处于启用状态。
- `void setEnabled(boolean enabled)` —— 临时开关本条登记：关闭后本条不再收事件，但登记仍在，可随时再打开。 与 `#close()` 的区别是 close 会彻底撤销。
- `boolean isRegistered()` —— 是否仍在总线中。
- `void close()` —— 撤销本条登记。重复调用无副作用。

### QQBotScope

- `String pluginId()` —— 归属插件 id。
- `int defaultOrder()` —— 本作用域登记的默认顺序（来自插件 `order()`）。
- `List<QQBotHandle> handles()` —— 当前作用域内的登记句柄（诊断与测试用）。
- `<E extends BotEvent> QQBotListenerBuilder<E> on(Class<E> type)`
- `QQBotListenerBuilder<BotEvent> on(Class<? extends BotEvent>... types)`
- `<E extends BotEvent> QQBotInterceptorBuilder<E> intercept(Class<E> type)`
- `QQBotInterceptorBuilder<BotEvent> intercept(Class<? extends BotEvent>... types)`
- `QQBotHandle onRaw(String eventName, Consumer<JsonNode> consumer)` —— 按官方事件名登记原始监听（收到事件体 d），排在处理器链最后。
- `QQBotHandle onRaw(String eventName, int order, Consumer<JsonNode> consumer)` —— 按官方事件名登记原始监听并指定顺序。
- `void close()` —— 撤销本作用域内全部登记。重复调用无副作用。

### QQBotEventHandler

- `void onEvent(E event)` —— 处理事件。异常只影响本处理器，不会中断同事件的其他处理器。
- `void onEvent(E event, EventContext ctx)` —— 需要 `EventContext` 时覆写本方法；默认忽略上下文调用单参数版本。

### QQBotEventInterceptor

- `Decision preHandle(E event, EventContext ctx)` —— 本事件的处置结论，返回 null 视为放行。
- `void after(E event, EventContext ctx)` —— 后置钩子：无论放行还是拦下都会调用（按执行顺序倒序），用于全量审计与耗时统计。 异常只记日志。
- `boolean failClosed()` —— 拦截器自身抛异常时的默认取向：`false`（默认）放行，避免一条规则挂掉导致 机器人整体哑火；权限/黑名单类建议返回 `true`，判不出来就当拦下。

### Decision

- `Decision proceed()`
- `Decision block(String reason)`
- `Decision block()`
- `Decision pending(DecisionHandle handle)` —— 待决：结论稍后由手柄给出；手柄已定论时等同于该结论。
- `Kind kind()`
- `String reason()`
- `DecisionHandle handle()`
- `boolean isBlocked()`
- `boolean isProceed()`

### DecisionHandle

- `void proceed()` —— 立即放行本事件给后续拦截器与处理器。
- `void block()` —— 立即拦下本事件：后续拦截器、业务处理器与原始监听都不再收到。
- `void block(String reason)` —— 立即拦下本事件并给出原因，写入 `EventContext` 供日志与诊断。
- `boolean isSettled()` —— 是否已经定论（含超时定论）。

### EventContext

- `BotEvent event()` —— 当前事件。
- `QQBot bot()` —— 当前机器人实例。
- `void put(String key, Object value)` —— 写入一个随本事件传递的属性；值为 null 等价于删除。
- `<T> T get(String key)` ——
- `Object remove(String key)`
- `Map<String, Object> attributes()` —— 只读属性视图。
- `boolean isBlocked()` —— 是否被某个拦截器拦下。
- `String blockedBy()` —— 拦下本事件的插件 id 或拦截器标识，未拦下为 null。
- `String blockReason()` —— 拦截原因（由 `Decision.block(reason)` 或 failClosed 定论给出）。
- `void runLater(Runnable task)` —— 把不挡分发路径的工作挪到善后线程池执行，例如提前放行后再回一句提示。 任务异常只记日志。善后队列已满或总线已关闭时任务被丢弃并计数， 因此不要把"必须完成"的逻辑放在这里。
- `long elapsedMillis()` —— 本事件从进入总线到现在的耗时（毫秒）。

### PartitionKeys

- `Object conversation(BotEvent event)` —— 返回该事件的会话键；无法判定时用事件 id 兜底。

### EventTargets


### BotEvent（所有事件基类）

- `String botName()` —— 来源机器人名字，未绑定时为 null。 - `String getEventId()` —— Payload 外层 id（事件 id，可用于 event_id 被动回复）。
- `Long getSeq()` —— Payload 外层 s（下行序列号）。
- `String getEventType()` —— Payload 外层 t（事件名）。
- `JsonNode getRaw()` —— 原始事件体 d。
- `QQBot bot()` / `String botName()` —— 事件自带来源实例；回复一律写 `event.bot().client()...`，多台机器人不串凭证

### GenericEvent（官方未给事件体规格时的兜底）


## 四、插件

### QQBotPlugin

- `String id()` —— 插件唯一标识，在同一台机器人上不可重复；建议使用小写字母加短横线，如 `check-in`。
- `int order()` —— 插件在链路中的默认顺序：数字小的先执行。 `#bind(QQBotScope)` 里没有显式写 `order(...)` 的登记会继承这个值， 因此拦截链的整体次序按插件 order 排；需要在插件内部再细分时才单独指定。
- `boolean required()` —— 是否为不可停用的安全类插件。声明为 true 时 `disable`/`unregister` 直接报错， 防止运维误操作把黑名单、权限校验这类前置拦截关掉。默认 false。
- `void bind(QQBotScope scope)` —— 声明订阅与拦截。只允许调用 `scope` 上的登记方法，不要在这里做阻塞初始化 （需要初始化请放到 `#onEnable(QQBot)`）。 抛异常视为插件装不上：注册表会撤销本次登记并向调用方抛出。
- `void onEnable(QQBot bot)` —— 装上或从停用状态恢复后调用，用于准备连接、预热缓存。异常会回滚本次安装。
- `void onDisable(QQBot bot)` —— 停用或卸载前调用，用于收尾（刷写计数、关闭线程）。 语义是"不再接新事件，在跑的跑完"：调用本钩子之前登记已经关闭开关， 已经排队的事件仍会执行完。本钩子异常只记日志，不影响卸载； 超过 5 秒未返回会告警并继续，钩子内不要再回调注册表。

### QQBotPluginInfo


### QQBotPluginRegistry

- `QQBotPluginInfo register(QQBotPlugin plugin)` —— 安装插件：开作用域 → `bind`（先关掉登记开关）→ `onEnable` 预热 → 打开开关。 开关在 `bind` 之后、`onEnable` 之前关闭，是为了让预热跑完之前 事件不会打到还没初始化好的插件上；`onEnable` 返回后才开始接事件。
- `boolean disable(String id)` —— 停用插件：先关闭它全部登记的开关（不接新事件、在跑的跑完），再调用 `onDisable`。
- `boolean enable(String id)` —— 恢复已停用的插件（重新打开登记开关并再次调用 `onEnable`）。
- `boolean unregister(String id)` —— 卸载插件：撤销其全部登记（拦截器与处理器一起走），再调用 `onDisable`。 已在执行的事件仍会跑完，不会被强行打断。
- `List<QQBotPluginInfo> list()` —— 已安装插件的快照，按安装先后排列。
- `Optional<QQBotPluginInfo> find(String id)` —— 按 id 取快照。
- `Optional<QQBotPlugin> plugin(String id)` —— 按 id 取插件实例（管理端点展示配置用）。
- `boolean contains(String id)`
- `String describe()` —— 人类可读的插件与登记清单，启动日志与排查用。
- `void shutdown()` —— 机器人释放时卸载全部插件（`onDisable` 异常只记日志），由 `QQBot#close()` 调用。

## 五、事件名 ↔ intent ↔ 事件类（从 `EventType` 抽取）

分发类型说明：`typed(X.class)`=强类型事件类；`generic()`=只发 `GenericEvent`，字段需 `getRaw()` 自己取；`channelMessage()`=频道消息族（事件类 `ChannelMessageEvent`，用 `getMessage()` 取 Message）；`audited()`=审核族（事件类 `MessageAuditedEvent`，用 `isPass()` 分流）。

| 事件名 | Intent | 分发 |
| --- | --- | --- |
| `READY` | —（无位移值） | ReadyEvent |
| `RESUMED` | —（无位移值） | ResumedEvent |
| `GUILD_CREATE` | `GUILDS` | GuildCreateEvent |
| `GUILD_UPDATE` | `GUILDS` | GuildUpdateEvent |
| `GUILD_DELETE` | `GUILDS` | GuildDeleteEvent |
| `CHANNEL_CREATE` | `GUILDS` | ChannelCreateEvent |
| `CHANNEL_UPDATE` | `GUILDS` | ChannelUpdateEvent |
| `CHANNEL_DELETE` | `GUILDS` | ChannelDeleteEvent |
| `GUILD_MEMBER_ADD` | `GUILD_MEMBERS` | GenericEvent（`getRaw()` 取字段） |
| `GUILD_MEMBER_UPDATE` | `GUILD_MEMBERS` | GenericEvent（`getRaw()` 取字段） |
| `GUILD_MEMBER_REMOVE` | `GUILD_MEMBERS` | GenericEvent（`getRaw()` 取字段） |
| `MESSAGE_CREATE` | `GUILD_MESSAGES` | ChannelMessageEvent（`getMessage()` 取 Message） |
| `MESSAGE_DELETE` | `GUILD_MESSAGES` | MessageDeleteEvent |
| `MESSAGE_REACTION_ADD` | `GUILD_MESSAGE_REACTIONS` | GenericEvent（`getRaw()` 取字段） |
| `MESSAGE_REACTION_REMOVE` | `GUILD_MESSAGE_REACTIONS` | GenericEvent（`getRaw()` 取字段） |
| `DIRECT_MESSAGE_CREATE` | `DIRECT_MESSAGE` | ChannelMessageEvent（`getMessage()` 取 Message） |
| `DIRECT_MESSAGE_DELETE` | `DIRECT_MESSAGE` | MessageDeleteEvent |
| `C2C_MESSAGE_CREATE` | `GROUP_AND_C2C_EVENT` | C2CMessageCreateEvent |
| `FRIEND_ADD` | `GROUP_AND_C2C_EVENT` | FriendAddEvent |
| `FRIEND_DEL` | `GROUP_AND_C2C_EVENT` | FriendDelEvent |
| `C2C_MSG_REJECT` | `GROUP_AND_C2C_EVENT` | C2CMsgRejectEvent |
| `C2C_MSG_RECEIVE` | `GROUP_AND_C2C_EVENT` | C2CMsgReceiveEvent |
| `GROUP_AT_MESSAGE_CREATE` | `GROUP_AND_C2C_EVENT` | GroupAtMessageCreateEvent |
| `GROUP_MESSAGE_CREATE` | `GROUP_AND_C2C_EVENT` | GroupMessageCreateEvent |
| `GROUP_ADD_ROBOT` | `GROUP_AND_C2C_EVENT` | GroupAddRobotEvent |
| `GROUP_DEL_ROBOT` | `GROUP_AND_C2C_EVENT` | GroupDelRobotEvent |
| `GROUP_BOT_PROACTIVE_MSG_CHANGE` | `GROUP_AND_C2C_EVENT` | GroupBotProactiveMsgChangeEvent |
| `GROUP_BOT_RECV_SCOPE_CHANGE` | `GROUP_AND_C2C_EVENT` | GroupBotRecvScopeChangeEvent |
| `GROUP_BOT_PERMISSION_CHANGE` | `GROUP_AND_C2C_EVENT` | GroupBotPermissionChangeEvent |
| `GROUP_MEMBER_ROLE_CHANGE` | `GROUP_AND_C2C_EVENT` | GroupMemberRoleChangeEvent |
| `GROUP_MSG_REJECT` | `GROUP_AND_C2C_EVENT` | GroupMsgRejectEvent |
| `GROUP_MSG_RECEIVE` | `GROUP_AND_C2C_EVENT` | GroupMsgReceiveEvent |
| `SUBSCRIBE_MESSAGE_STATUS` | `GROUP_AND_C2C_EVENT` | SubscribeMessageStatusEvent |
| `GROUP_MEMBER_ADD` | `GROUP_MEMBER_EVENT` | GroupMemberAddEvent |
| `GROUP_MEMBER_REMOVE` | `GROUP_MEMBER_EVENT` | GroupMemberRemoveEvent |
| `GROUP_JOIN_REQUEST` | `GROUP_MEMBER_EVENT` | GroupJoinRequestEvent |
| `INTERACTION_CREATE` | `INTERACTION` | InteractionCreateEvent |
| `MESSAGE_AUDIT_PASS` | `MESSAGE_AUDIT` | MessageAuditedEvent（`isPass()` 分流） |
| `MESSAGE_AUDIT_REJECT` | `MESSAGE_AUDIT` | MessageAuditedEvent（`isPass()` 分流） |
| `FORUM_THREAD_CREATE` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `FORUM_THREAD_UPDATE` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `FORUM_THREAD_DELETE` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `FORUM_POST_CREATE` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `FORUM_POST_DELETE` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `FORUM_REPLY_CREATE` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `FORUM_REPLY_DELETE` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `FORUM_PUBLISH_AUDIT_RESULT` | `FORUMS_EVENT` | GenericEvent（`getRaw()` 取字段） |
| `AUDIO_START` | `AUDIO_ACTION` | GenericEvent（`getRaw()` 取字段） |
| `AUDIO_FINISH` | `AUDIO_ACTION` | GenericEvent（`getRaw()` 取字段） |
| `AUDIO_ON_MIC` | `AUDIO_ACTION` | GenericEvent（`getRaw()` 取字段） |
| `AUDIO_OFF_MIC` | `AUDIO_ACTION` | GenericEvent（`getRaw()` 取字段） |
| `OPEN_FORUM_THREAD_CREATE` | —（无位移值） | OpenForumEvent |
| `OPEN_FORUM_THREAD_UPDATE` | —（无位移值） | OpenForumEvent |
| `OPEN_FORUM_THREAD_DELETE` | —（无位移值） | OpenForumEvent |
| `OPEN_FORUM_POST_CREATE` | —（无位移值） | OpenForumEvent |
| `OPEN_FORUM_POST_DELETE` | —（无位移值） | OpenForumEvent |
| `OPEN_FORUM_REPLY_CREATE` | —（无位移值） | OpenForumEvent |
| `OPEN_FORUM_REPLY_DELETE` | —（无位移值） | OpenForumEvent |
| `AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER` | —（无位移值） | AudioOrLiveChannelMemberEvent |
| `AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT` | —（无位移值） | AudioOrLiveChannelMemberEvent |
| `AT_MESSAGE_CREATE` | `PUBLIC_GUILD_MESSAGES` | ChannelMessageEvent（`getMessage()` 取 Message） |
| `PUBLIC_MESSAGE_DELETE` | `PUBLIC_GUILD_MESSAGES` | MessageDeleteEvent |

## 六、Intents 位值

| 常量 | 位 | 十进制 | 说明 |
| --- | --- | --- | --- |
| `GUILDS` | 1<<0 | 1 | 频道事件：GUILD_CREATE/UPDATE/DELETE、CHANNEL_CREATE/UPDATE/DELETE |
| `GUILD_MEMBERS` | 1<<1 | 2 | 频道成员事件：GUILD_MEMBER_ADD/UPDATE/REMOVE |
| `GUILD_MESSAGES` | 1<<9 | 512 | 私域频道消息事件：MESSAGE_CREATE、MESSAGE_DELETE |
| `GUILD_MESSAGE_REACTIONS` | 1<<10 | 1024 | 频道表情表态事件：MESSAGE_REACTION_ADD/REMOVE |
| `DIRECT_MESSAGE` | 1<<12 | 4096 | 频道私信事件：DIRECT_MESSAGE_CREATE、DIRECT_MESSAGE_DELETE |
| `GROUP_MEMBER_EVENT` | 1<<24 | 16777216 | 群成员事件：GROUP_MEMBER_ADD/REMOVE、GROUP_JOIN_REQUEST |
| `GROUP_AND_C2C_EVENT` | 1<<25 | 33554432 | QQ 群聊与单聊事件：GROUP_AT_MESSAGE_CREATE、C2C_MESSAGE_CREATE、FRIEND_ADD、 GROUP_BOT_RECV_SCOPE_CHANGE 等。 2026-12-11 新增的 GROUP_BOT_PROACTIVE_MSG_CHANGE / GROUP_BOT_PERMISSION_CHANGE / GROUP_MEMBER_ROLE_CHANGE 也归属本位，但官方 Intents 清单未列出； GROUP_MSG_RECEIVE / GROUP_MSG_REJECT 已于 2026-12-18 下线并从官方清单移除。 |
| `INTERACTION` | 1<<26 | 67108864 | 互动事件：INTERACTION_CREATE |
| `MESSAGE_AUDIT` | 1<<27 | 134217728 | 消息审核事件：MESSAGE_AUDIT_PASS/REJECT |
| `FORUMS_EVENT` | 1<<28 | 268435456 | 私域论坛事件：FORUM_THREAD/POST/REPLY_* |
| `AUDIO_ACTION` | 1<<29 | 536870912 | 音频事件：AUDIO_START/FINISH/ON_MIC/OFF_MIC |
| `PUBLIC_GUILD_MESSAGES` | 1<<30 | 1073741824 | 公域频道消息事件：AT_MESSAGE_CREATE、PUBLIC_MESSAGE_DELETE |

组合用 `Intents.of(Intents.A, Intents.B)`（返回 long），配到 `QQBotConfig.Builder.intents(long)`。
官方未公布位移值的 `OPEN_FORUM_*` / `AUDIO_OR_LIVE_CHANNEL_MEMBER_*` 事件，需按平台授予的原始掩码自行配置 intents。

## 七、QQBotConfig 全参数与默认值

| 参数 | Builder 方法 | 配置键（starter） | 默认值 |
| --- | --- | --- | --- |
| `baseUrl` (String) | `.baseUrl(...)` | `qqbot.shared.base-url` / `qqbot.bots.<实例名>.base-url` | `"https://api.bot.qq.com"` |
| `intents` (long) | `.intents(...)` | `qqbot.shared.intents` / `qqbot.bots.<实例名>.intents` | `Intents.GROUP_AND_C2C_EVENT` |
| `shard` (int[]) | `.shard(...)` | `qqbot.shared.shard` / `qqbot.bots.<实例名>.shard` | `{0, 1}` |
| `maxRetries` (int) | `.maxRetries(...)` | `qqbot.shared.max-retries` / `qqbot.bots.<实例名>.max-retries` | `3` |
| `retryBaseDelayMs` (long) | `.retryBaseDelayMs(...)` | `qqbot.shared.retry-base-delay-ms` / `qqbot.bots.<实例名>.retry-base-delay-ms` | `500` |
| `retryMaxDelayMs` (long) | `.retryMaxDelayMs(...)` | `qqbot.shared.retry-max-delay-ms` / `qqbot.bots.<实例名>.retry-max-delay-ms` | `30000` |
| `requestsPerSecond` (int) | `.requestsPerSecond(...)` | `qqbot.shared.requests-per-second` / `qqbot.bots.<实例名>.requests-per-second` | `20` |
| `connectTimeoutMs` (int) | `.connectTimeoutMs(...)` | `qqbot.shared.connect-timeout-ms` / `qqbot.bots.<实例名>.connect-timeout-ms` | `10000` |
| `readTimeoutMs` (int) | `.readTimeoutMs(...)` | `qqbot.shared.read-timeout-ms` / `qqbot.bots.<实例名>.read-timeout-ms` | `15000` |
| `writeTimeoutMs` (int) | `.writeTimeoutMs(...)` | `qqbot.shared.write-timeout-ms` / `qqbot.bots.<实例名>.write-timeout-ms` | `15000` |
| `reconnectBaseDelayMs` (long) | `.reconnectBaseDelayMs(...)` | `qqbot.shared.reconnect-base-delay-ms` / `qqbot.bots.<实例名>.reconnect-base-delay-ms` | `1000` |
| `reconnectMaxDelayMs` (long) | `.reconnectMaxDelayMs(...)` | `qqbot.shared.reconnect-max-delay-ms` / `qqbot.bots.<实例名>.reconnect-max-delay-ms` | `60000` |
| `reconnectSameErrorLimit` (int) | `.reconnectSameErrorLimit(...)` | `qqbot.shared.reconnect-same-error-limit` / `qqbot.bots.<实例名>.reconnect-same-error-limit` | `5` |
| `eventThreads` (int) | `.eventThreads(...)` | `qqbot.shared.event-threads` / `qqbot.bots.<实例名>.event-threads` | `4` |
| `eventQueueCapacity` (int) | `.eventQueueCapacity(...)` | `qqbot.shared.event-queue-capacity` / `qqbot.bots.<实例名>.event-queue-capacity` | `512` |
| `decisionTimeoutMs` (long) | `.decisionTimeoutMs(...)` | `qqbot.shared.decision-timeout-ms` / `qqbot.bots.<实例名>.decision-timeout-ms` | `2000` |
| `dedupeEnabled` (boolean) | `.dedupeEnabled(...)` | `qqbot.shared.dedupe-enabled` / `qqbot.bots.<实例名>.dedupe-enabled` | `false` |
| `dedupeMaxEntries` (int) | `.dedupeMaxEntries(...)` | `qqbot.shared.dedupe-max-entries` / `qqbot.bots.<实例名>.dedupe-max-entries` | `4096` |
| `dedupeTtlMs` (long) | `.dedupeTtlMs(...)` | `qqbot.shared.dedupe-ttl-ms` / `qqbot.bots.<实例名>.dedupe-ttl-ms` | `300000` |

- 构造入口：`Builder builder(String appId, String appSecret)`

## 八、异常与错误码判定

### QQBotException


### ApiException

- `int getHttpStatus()`
- `long getErrCode()`
- `String getTraceId()`
- `String getRawBody()`
- `boolean isPendingAudit()` —— 304023/304024：推送/回复消息异步调用成功，等待人工审核（HTTP 201/202）。 见 发送子频道消息-错误码
- `boolean isRateLimited()` —— 429：频率限制。官方 2026-12-18「错误处理与重试策略」把频控类错误排除在可重试白名单之外， SDK 因此不再对 429 自动重试，需业务侧降低发送频率或改走被动回复。
- `boolean isServerError()` —— 50000000~59999999：服务端内部错误。官方列为可重试，要求指数退避（1s、2s、4s…）加随机抖动并设总次数上限。 见 错误处理与重试策略
- `boolean isTokenInvalid()` —— 40011027：AccessToken 无效或过期。官方要求重新调用获取 access_token 接口拿到新凭证后再重试。
- `boolean isRetryable()` —— 官方可重试白名单：仅 `#isServerError()` 与 `#isTokenInvalid()` 两类， 其余 err_code（含 429 与各业务频控码）一律不可重试；无限重试会被平台暂停该机器人的接口能力。
- `boolean isRecalledByOtherMember()` —— 40064009：撤回的群消息已被**其他成员**撤回。 官方自 2026-11-27 起用独立错误码区分「已被其他成员撤回」与「已被本机器人撤回」， 见 撤回群聊消息-错误码
- `boolean isAlreadyRecalledByBot()` —— 40064010：群消息已被本机器人撤回，无法重复操作。判断口径同 `#isRecalledByOtherMember()`。
- `boolean isRecallWindowExceeded()` —— 40064004：已超出群消息撤回时限（消息发送超过 2 分钟）。

### QQBotAuthException

- `int getPlatformCode()` —— 平台业务错误码，无法解析时为 0。
- `boolean isFatal()` —— 是否永久错误（重试不可恢复）。

### WsCloseCode 常量与分类

- `int INVALID_OPCODE = 4001`
- `int INVALID_PAYLOAD = 4002`
- `int INVALID_SEQ = 4007`
- `int INVALID_SESSION = 4006`
- `int RATE_LIMITED = 4008`
- `int SESSION_TIMEOUT = 4009`
- `int INVALID_SHARD = 4010`
- `int SHARDING_REQUIRED = 4011`
- `int INVALID_VERSION = 4012`
- `int INVALID_INTENT = 4013`
- `int DISALLOWED_INTENT = 4014`
- `int BOT_OFFLINE = 4914` —— 机器人已下架，只允许连接沙箱环境，不可重连。
- `int BOT_BANNED = 4915` —— 机器人已封禁，不允许连接，需申请解封。
- `boolean canResume(int code)` —— 是否可重试 RESUME（官方：仅 4008/4009）。
- `boolean canIdentify(int code)` —— 是否可重试 IDENTIFY。
- `boolean isFatal(int code)` —— 不可恢复错误：4914/4915 必须停止连接。
- `boolean isConfigFatal(int code)` —— 配置/权限类关闭码：官方标注 RESUME 与 IDENTIFY 均不可重试，重连不会自愈， 需修改 opcode 使用、shard、version、intents 配置或去平台补权限。

## 九、网关生命周期

### GatewayLifecycleListener（编程式，`client.onGatewayLifecycle(...)`）

- `void onConnected(String sessionId, boolean resumed)` —— 鉴权成功：首次 READY 或断线后 RESUMED。
- `void onReconnecting(int attempt, long delayMs, String mode)` —— 计划第 `attempt` 次退避重连，`delayMs` 后发起，mode 为 identify 或 resume。
- `void onFatal(int code, String message)` —— 不可恢复错误，网关已停止重连；修复凭证/权限后显式调用 `start()` 才会重新连接。
- `void onShutdown()` —— 网关因 `shutdown()` 停止。

### QQBotClient 生命周期与启停

- `void start()` —— 启动 WebSocket 网关（自动鉴权、心跳、断线重连、会话恢复）。
- `QQBotClient onGatewayLifecycle(GatewayLifecycleListener listener)` —— 注册网关生命周期回调（2.0+）：连接成功、重连计划、不可恢复错误停连、关闭。
- `void removeGatewayLifecycle(GatewayLifecycleListener listener)` —— 注销网关生命周期回调。
- `BotApi bot()` —— 官方：机器人章节接口 GET /users/@me、GET /users/@me/guilds、GET /v2/groups/{group_openid}/bot_state、POST /v2/generate_url_link（详情/频道列表/群内状态/分享链接）。
- `GroupApi group()` —— 官方：消息收发/群聊接口 POST /v2/groups/{group_openid}/messages、DELETE .../messages/{message_id}、POST .../files（发消息/撤回/富媒体上传）。
- `GroupManageApi groupManage()` —— 官方：群聊管理章节 17 个接口（群信息/群公告列表/群成员/批量移除/黑名单/禁言/入群申请与审批/自动审批策略）。
- `C2CApi c2c()` —— 官方：消息收发/单聊接口 POST /v2/users/{user_openid}/messages、.../stream_messages、DELETE .../messages/{message_id}、POST .../files、GET .../info（发消息/流式/撤回/富媒体/用户信息，含输入中与唤醒消息）。
- `ChannelApi channel()` —— 官方：消息收发/频道接口 POST /channels/{channel_id}/messages、DELETE .../messages/{message_id}、POST /users/@me/dms、POST /dms/{guild_id}/messages（子频道与私信）。
- `InteractionApi interaction()` —— 官方：PUT /interactions/{interaction_id}（互动事件响应，按钮点击回执）。
- `ChannelManageApi channelManage()` —— 官方：频道管理章节 6 个接口 GET /guilds/{guild_id}、GET /guilds/{guild_id}/channels、POST .../channels、GET/PUT/PATCH/DELETE /channels/{channel_id}（频道与子频道增删改查）。
- `MenuApi menu()` —— 官方：GET /v2/menu、PUT /v2/menu（查询与修改全局自定义菜单，仅单聊场景生效）。
- `PanelApi panel()` —— 官方：/v2/panels 系列 6 个接口（指令面板列表/创建/详情/修改/删除/关联对象）。
- `GatewayInfoApi gatewayInfo()` —— 官方：GET /gateway（获取通用 WSS 接入点）。SDK 内部建连已自动调用，业务侧一般无需使用。
- `GuildMemberApi guildMember()` —— 官方：频道管理/频道成员 5 个接口（在线成员数/成员列表 after 游标/身份组成员 start_index 翻页/成员详情/删除成员），多数需私域机器人开通。
- `GuildRoleApi guildRole()` —— 官方：频道管理/身份组管理 6 个接口（身份组列表/创建/修改/删除/成员加组/成员退组），role_id=5 加退组需带子频道。
- `ChannelPermissionApi channelPermission()` —— 官方：频道管理/子频道权限 4 个接口（用户权限与身份组权限的查询/修改，add/remove 双位掩码，修改成功返回 204）。
- `GuildSpeakApi guildSpeak()` —— 官方：频道管理/发言管理 4 个接口（消息频率设置查询、全员/指定成员/批量成员禁言，mute_seconds 为秒字符串）。
- `AnnouncementApi announcement()` —— 官方：频道管理/公告 2 个接口（创建频道公告、删除公告，message_id 支持 all 哨兵清空）。 官方 2026-12-18 起把这两个接口标注为【已下线】，说明仅作历史资料保留。
- `PinApi pin()` —— 官方：频道管理/精华消息 3 个接口（添加/删除/获取精华，单频道上限 20 条）。
- `ReactionApi reaction()` —— 官方：消息收发/表情表态 3 个接口（发表/删除表态成功 204，获取表态用户列表用 cookie 翻页），仅频道场景。
- `ScheduleApi schedule()` —— 官方：频道管理/日程 5 个接口（日程列表/详情/创建/修改/删除，since 为毫秒时间戳）。 官方 2026-12-23 起把这 5 个接口页面全部标注为【已下线】，说明仅作历史资料保留，官方未给出替代接口。
- `ChannelAudioApi channelAudio()` —— 官方：频道管理/音频 3 个接口（音频控制 status 0~3、机器人上麦/下麦）。
- `ThreadApi thread()` —— 官方：频道管理/论坛帖子 4 个接口（帖子列表 is_finish 翻页/详情/发表返回异步 task_id/删除 204）。
- `ApiPermissionApi apiPermission()` —— 官方：频道管理/接口授权管理 2 个接口（获取频道可用权限列表、发送授权链接，默认每频道每天 3 条，最终需频道管理员确认）。
- `MaterialApi material()` —— 官方：消息收发/素材管理 4 个接口（prepare/直传 presigned_url 取 ETag/complete 换 qqbot-media:// 引用，查询与删除释放 100 张配额）。
- `GatewayClient gateway()`
- `QQBotEventBus bus()` —— 事件总线（2.0+）：订阅、拦截、去重与登记诊断都在此处。
- `QQBotConfig getConfig()`
- `void stop()` —— 断开网关，保留事件总线、订阅登记与 HTTP 资源，可再次 `#start()`。
- `void shutdown()` —— 关闭网关、事件通道与 HTTP 资源。
- `void close()`

## 十、多实例运行时（`cn.meilinkj.qqbot.runtime`）

### QQBot

- `void onConnected(String sessionId, boolean resumed)`
- `void onReconnecting(int attempt, long delayMs, String mode)`
- `void onFatal(int code, String message)`
- `void onShutdown()`
- `QQBot of(QQBotDefinition definition)`
- `QQBot of(String name, QQBotConfig config)` —— 用配置构造一台自动启动、非备机的实例。
- `String name()`
- `QQBotDefinition definition()`
- `QQBotClient client()` —— 接口调用入口（发消息、群管理、富媒体等）。
- `QQBotEventBus bus()` —— 本实例的事件总线：订阅、拦截、去重、诊断。
- `QQBotPluginRegistry plugins()` —— 本实例的插件注册表：动态安装、停用、卸载功能插件。
- `QQBotStatus status()`
- `boolean isPassive()` —— 备机模式：网关连接与生命周期回调照常，业务事件直接丢弃。
- `void passive(boolean passive)` —— 运行时切换备机模式，主备即时互换（已排队的事件不受影响）。
- `QQBot start()` —— 启动网关连接。已连接或正在连接时重复调用只记日志，不会重复建连； 从 `QQBotStatus#FATAL` 恢复需要再次调用本方法。
- `void stop()` —— 主动断开网关，保留事件总线、插件登记与 HTTP 资源，可再次 `#start()`。
- `void close()` —— 断开网关、卸载全部插件并释放线程与连接池；本实例不可再启动。
- `String describe()` —— 实例状态、总线登记与插件清单的多行快照，启动日志与排查用。

### QQBotManager

- `QQBotManager attach(QQBotConfigSource configSource)` —— 挂载配置源：立即全量同步一次，并订阅后续变更。重复挂载会替换旧配置源。
- `boolean isClosed()` —— 管理器是否已释放：关闭后不再接受挂载与同步。
- `QQBotConfigSource source()` —— 当前挂载的配置源，未挂载时为 null。
- `QQBot add(QQBotDefinition definition)` —— 新增一台实例。已存在同名实例时报错，请用 `#update(QQBotDefinition)` 或 `#sync(Collection)`。
- `QQBot update(QQBotDefinition definition)` —— 新增或替换：同名实例且定义完全相同则原样保留，否则关闭旧实例并按新定义重建。
- `boolean remove(String name)` —— 移除并释放一台实例。
- `Diff sync(Collection<QQBotDefinition> definitions)` —— 按名字与现有实例做增量同步：新增、重建、删除一次完成。
- `Optional<QQBot> find(String name)` —— 按名字取实例。
- `QQBot get(String name)` —— 按名字取实例，不存在时抛异常。
- `QQBot first()` —— 第一台实例，适合"只有一个机器人"的便捷写法。没有实例时抛异常。
- `List<QQBot> bots()` —— 实例快照，按登记先后排列。
- `List<String> names()`
- `void addListener(QQBotManagerListener listener)` —— 注册实例增删回调（用于把插件、注解订阅装配到新实例上）。
- `void removeListener(QQBotManagerListener listener)`
- `void startAll()` —— 启动全部实例（已连接的会跳过）。
- `void stopAll()` —— 断开全部实例网关，保留实例与登记。
- `void close()` —— 释放全部实例并关闭管理器：之后配置源再怎么推送也不会重建实例， `attach`/`add`/`update` 会直接报错。
- `String describe()` —— 全部实例的诊断快照。
- `record Diff(List<String> added, List<String> updated, List<String> removed, List<String> unchanged)` —— 一次同步的结果，用于日志与接口回执。

### QQBotDefinition

- `QQBotDefinition of(String name, QQBotConfig config)` —— 默认自动启动、非备机。
- `Builder builder(String name, QQBotConfig config)`
- `String name()`
- `QQBotConfig config()`
- `boolean autoStart()` —— 是否随管理器启动自动连接网关。
- `boolean passive()` —— 备机模式：保持网关连接与生命周期回调，但事件不派发给处理器。
- `Map<String, String> tags()` —— 自定义标签，供宿主自己按环境分组，SDK 不参与语义。
- `Builder autoStart(boolean autoStart)`
- `Builder passive(boolean passive)`
- `Builder tag(String key, String value)`
- `Builder tags(Map<String, String> tags)`
- `QQBotDefinition build()`

### QQBotStatus

- `boolean isLive()` —— 是否处于可收发事件的状态。
- `boolean isTerminal()` —— 是否已经不会再自动恢复。

### QQBotConfigSource

- `List<QQBotDefinition> load()` —— 读取当前全部实例定义；重复的名字会在同步时报错。
- `void onChange(QQBotConfigChangeListener listener)` —— 注册变更回调。默认实现什么都不做，即只在 `QQBotManager#attach` 时同步一次； 需要热更新时覆盖本方法，并在配置变化时调用回调给出 全量 定义。

### InMemoryQQBotConfigSource

- `List<QQBotDefinition> load()`
- `void onChange(QQBotConfigChangeListener listener)`
- `InMemoryQQBotConfigSource put(QQBotDefinition definition)` —— 新增或替换一台定义（按名字判定），随后推送全量变更。
- `boolean remove(String name)` —— 移除一台定义；不存在时返回 false 且不推送。
- `InMemoryQQBotConfigSource replaceAll(Collection<QQBotDefinition> newDefinitions)` —— 用新的全量集合替换现有内容。
- `Optional<QQBotDefinition> find(String name)`
- `int size()`

### QQBotManagerListener

- `void onBotAdded(QQBot bot)` —— 实例已创建并登记（是否已连接取决于定义的 `autoStart`）。
- `void onBotRemoved(QQBot bot)` —— 实例已卸载插件并释放资源。

### QQBotConfigChangeListener

- `void definitionsChanged(List<QQBotDefinition> definitions)`

## 十一、Spring Boot starter

### QQBotProperties 配置键

`QQBotProperties` 分两层：顶层三项控制装配，其余全部在内部类 `Settings` 上，既可写在 `qqbot.shared.<kebab>`（全局默认），也可写在 `qqbot.bots.<实例名>.<kebab>`（实例覆盖）。

| 键 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `qqbot.enabled` | boolean | `true` | 是否装配机器人相关 Bean。 |
| `qqbot.attach-at-startup` | boolean | `true` | 应用就绪后是否把配置源挂到管理器上（挂载即建实例，并按各台 autoStart 连接）；`qqbot.bots` 为空时跳过挂载。 |
| `qqbot.fail-on-unknown-bots` | boolean | `false` | 注解里写了 `bots="名字"` 但实例清单中没有这台机器人时，是否直接让启动失败。 默认 false：挂载完成后打一条 WARN 并列出合法实例名。 |

以下键写在 `qqbot.shared.` 或 `qqbot.bots.<实例名>.` 后面（实例级优先，未配置回落全局，再回落 SDK 默认）：

| 键后缀 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `app-id` | String | `（无默认，可为空）` | |
| `app-secret` | String | `（无默认，可为空）` | |
| `base-url` | String | `（无默认，可为空）` | |
| `intents` | Long | `（无默认，可为空）` | |
| `shard-id` | Integer | `（无默认，可为空）` | |
| `num-shards` | Integer | `（无默认，可为空）` | |
| `max-retries` | Integer | `（无默认，可为空）` | |
| `retry-base-delay-ms` | Long | `（无默认，可为空）` | |
| `retry-max-delay-ms` | Long | `（无默认，可为空）` | |
| `requests-per-second` | Integer | `（无默认，可为空）` | |
| `connect-timeout-ms` | Integer | `（无默认，可为空）` | |
| `read-timeout-ms` | Integer | `（无默认，可为空）` | |
| `write-timeout-ms` | Integer | `（无默认，可为空）` | |
| `reconnect-base-delay-ms` | Long | `（无默认，可为空）` | |
| `reconnect-max-delay-ms` | Long | `（无默认，可为空）` | |
| `reconnect-same-error-limit` | Integer | `（无默认，可为空）` | |
| `event-threads` | Integer | `（无默认，可为空）` | |
| `event-queue-capacity` | Integer | `（无默认，可为空）` | |
| `decision-timeout-ms` | Long | `（无默认，可为空）` | |
| `dedupe-enabled` | Boolean | `（无默认，可为空）` | |
| `dedupe-max-entries` | Integer | `（无默认，可为空）` | |
| `dedupe-ttl-ms` | Long | `（无默认，可为空）` | |
| `auto-start` | Boolean | `（无默认，可为空）` | |
| `passive` | Boolean | `（无默认，可为空）` | |
| `tags` | Map<String, String> | `new LinkedHashMap<>()` | |

### GatewayLifecycleEvent
- `record Connected(String sessionId, boolean resumed)` —— 鉴权成功：首次 READY 或断线后 RESUMED。
- `record Reconnecting(int attempt, long delayMs, String mode)` —— 计划第 attempt 次退避重连，delayMs 后发起，mode 为 identify 或 resume。
- `record Fatal(int code, String message)` —— 不可恢复错误，网关已停止重连；修复后需显式 start()。code 无法判定时为 0。
- `record Shutdown()` —— 网关因 shutdown() 停止。

### QQBotInterceptor
- `Class<? extends BotEvent>[] value()` = `{}` —— 拦截的事件类型；为空则取方法参数类型。
- `String[] bots()` = `{}` —— 归属的机器人实例名；为空表示所有实例。
- `int order()` = `Integer.MIN_VALUE` —— 拦截器之间的顺序，数字小的先判定；不填则继承 Bean 的 `@Order`。
- `boolean failClosed()` = `false` —— 本拦截器抛异常或待决超时时按"拦下"处理，权限与黑名单类建议开启。
- `boolean byConversation()` = `false` —— 按会话串行：同一条会话的前后事件严格顺序判定。

### QQBotLifecycle
- `Class<? extends GatewayLifecycleEvent>[] value()` = `{}` —— 订阅的生命周期事件类型；为空则按方法参数类型推断。显式指定时每个类型须可赋给参数类型。
- `String[] bots()` = `{}` —— 归属的机器人实例名；为空表示所有实例。

### QQBotListener
- `Class<? extends BotEvent>[] value()` = `{}` —— 订阅的事件类型；为空则取方法参数类型。
- `String[] bots()` = `{}` —— 归属的机器人实例名；为空表示所有实例。名字谁都不匹配时挂载后告警，可用 qqbot.fail-on-unknown-bots 升级为启动失败。
- `int order()` = `Integer.MIN_VALUE` —— 执行顺序，数字小的先执行；不填则继承 Bean 的 `@Order`。
- `boolean byConversation()` = `false` —— 按会话串行：同群/同频道的事件严格顺序执行，慢处理器只堵住自己那条通道。

## 十二、示例工程入口（可直接跑）

- `example.event.EventListenerSamples`
- `example.gateway.GatewayStatusWatch`
- `example.gettingstarted.HelloGroupBot`
- `example.manage.ChannelManageSamples`
- `example.manage.GroupManageSamples`
- `example.manage.MenuAndPanelSamples`
- `example.message.C2CStreamSample`
- `example.message.GroupMessageSamples`
- `example.message.RichMediaSamples`
- `example.multi.MultiBotDemo`
- `example.plugin.BlacklistPlugin`
- `example.plugin.EchoPlugin`
- `example.springboot.SpringBootEchoApplication`
- `example.springboot.config.BotPluginsConfiguration`
- `example.springboot.lifecycle.GatewayHealthIndicator`
- `example.springboot.listener.EchoListener`
- `example.springboot.listener.GroupMessageCounter`
- `example.springboot.listener.SensitiveWordInterceptor`
- `example.support.BotEnv`

