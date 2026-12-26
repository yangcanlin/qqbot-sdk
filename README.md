# QQ 开放平台机器人 Java SDK（V2）

> **📌 主仓库在 [Gitee](https://gitee.com/meilinkj/qqbot-sdk)**：代码更新、[Issues](https://gitee.com/meilinkj/qqbot-sdk/issues)、[PR](https://gitee.com/meilinkj/qqbot-sdk/pulls) 请全部前往 Gitee，GitHub 仅为自动同步镜像。📚 **完整文档见 [Gitee Wiki](https://gitee.com/meilinkj/qqbot-sdk/wikis/00-home)**。
>
> 最后修改时间：2026-12-27 02:30:11

严格对齐 [QQ 机器人官方开发文档（api-v2）](https://bot.q.qq.com/wiki/develop/api-v2/) 的 Java SDK，**不兼容 OneBot / Simbot / NapCat / SnowLuma 等非官方协议**。官方有的接口大类，SDK 按同一条线组织：

- **消息收发**：群聊 @回复、单聊 C2C（含流式打字机消息与 **自动建议 `suggest_prompt`**）、频道消息与私信、富媒体图片视频语音文件（URL 直传 / 二进制 / 分片 / 素材库引用）、Markdown 与图文卡片（群聊与单聊均支持 `replyMarkdown` 被动回复）、按钮互动与回执、撤回与引用回复（撤回失败可用 `ApiException` 判定区分被其他成员撤回 / 已被本机器人撤回 / 超出时限）
- **管理能力**：群聊管理（群信息与群主 / 成员 / 黑名单 / 禁言 / 入群申请审批 / 自动审批策略 / **群公告与入群须知列表**）、频道管理（子频道增删改查、频道成员、身份组与子频道权限、发言禁言、公告（官方 2026-12-18 起已下线）、精华消息、日程（官方 2026-12-23 起已下线）、音频麦位、论坛帖子、接口授权）、机器人信息（详情 / 频道列表 / 群内状态含 **管理员权限项 `admin_permissions`** / 分享链接）、自定义菜单与指令面板、表情表态
- **事件与网关**：**62 个官方事件名**全覆盖（强类型事件 + `GenericEvent` / `onRaw` 兜底），含 2026-12-11 新增的群机器人接收范围 / 主动消息许可 / 群身份 / 群管理员权限 4 个变更事件；AccessToken 自动刷新，网关心跳 / 指数退避重连 / 会话 Resume，配置类与不可恢复关闭码可判定，凭证永久错误自动停连并回调生命周期
- **运行时**：事件总线 `client.bus()` 统一入口——顺序、拦截器与 `Decision`、按会话分区串行、待决超时、去重、句柄与统计；`QQBotManager` + `QQBotConfigSource` 管多台机器人并支持运行期热更新与 `passive` 主备，配置留空即零实例启动、机器人由管理界面在运行期动态增删；`QQBotPlugin` 把一组订阅与拦截规则做成可装卸插件
- **工程化**：Java 17+，轻量依赖（Jackson 3 + OkHttp + Java-WebSocket + SLF4J），core 与 api 合并为**单一构件**；同步方法按需提供 `xxxAsync` 异步版；HTTP 重试严格对齐官方「错误处理与重试策略」白名单（仅服务端内部错误 `50000000~59999999` 退避重试、`40011027` 换新 access_token 后重试，**429 频控不自动重试**）；Spring Boot 3 Starter 支持两级配置与注解式 `@QQBotListener` / `@QQBotInterceptor` / `@QQBotLifecycle`；224 项单元测试，Apache License 2.0

## 安装

```xml
<dependency>
    <groupId>cn.meilinkj.qqbot</groupId>
    <artifactId>qqbot-sdk</artifactId>
    <!-- 版本参考 Maven 仓库最新版本 -->
</dependency>
```

Spring Boot 项目改用 `cn.meilinkj.qqbot:qqbot-sdk-spring-boot-starter`。变更内容见 [CHANGELOG.md](CHANGELOG.md)。

SDK 自 2.0.2 起内置 **Jackson 3**（`tools.jackson`）：`BotEvent.getRaw()`、`onRaw(Consumer<JsonNode>)`、`JsonUtil.mapper()` 等给出的是 `tools.jackson.databind.JsonNode` / `ObjectMapper`，Jackson 注解仍是 `com.fasterxml.jackson.annotation` 不变。Jackson 2 与 3 包名不同、互不冲突，因此 Spring Boot 3 工程照常引入，Spring Boot 4 与 SDK 同用 Jackson 3。

## 快速开始

凭证在 [QQ 开放平台](https://q.qq.com) 创建机器人后获取，通过环境变量注入，**不要硬编码**。

```java
QQBotConfig config = QQBotConfig.builder(appId, appSecret)
        .intents(Intents.of(Intents.GROUP_AND_C2C_EVENT))
        .build();

try (QQBotClient client = new QQBotClient(config)) {
    // 事件订阅统一走事件总线，登记要写在 start() 之前
    client.bus().on(GroupAtMessageCreateEvent.class)
            .register(e -> client.group()
                    .replyText(e.getGroupOpenid(), e.getId(), "回声: " + e.getContent()));
    client.bus().on(C2CMessageCreateEvent.class)
            .register(e -> client.c2c()
                    .replyText(e.getAuthor().getUserOpenid(), e.getId(), "回声: " + e.getContent()));
    client.start();
    Thread.currentThread().join();
}
```

多台机器人、插件化功能、Spring Boot 注解式写法则见 [08-多机器人与插件](https://gitee.com/meilinkj/qqbot-sdk/wikis/08-多机器人与插件/01-QQBot运行时门面) 与 [07-Spring-Boot集成](https://gitee.com/meilinkj/qqbot-sdk/wikis/07-Spring-Boot集成/01-依赖与自动装配)。

## 📚 详细文档（Gitee Wiki）

Wiki 按**十章 55 页**专题组织：从「这是什么、五分钟跑通」到核心概念、配置与网关生命周期、消息收发、事件订阅、能力接口、Spring Boot 集成、多机器人与插件、运维与排错，最后两页是官方接口与事件名的全量对照表。每篇都给 Java 写法，编程式与 Spring Boot 注解式并列，配官方定义 → SDK 实现 → 示例 → 注意事项。

- [00-首页](https://gitee.com/meilinkj/qqbot-sdk/wikis/00-home)：导航与三条硬规则
- [01-开始使用](https://gitee.com/meilinkj/qqbot-sdk/wikis/01-开始使用/01-这个SDK是什么)：它是什么 · 安装与依赖 · 五分钟跑通第一个机器人 · 上线前检查清单
- [02-核心概念](https://gitee.com/meilinkj/qqbot-sdk/wikis/02-核心概念/01-整体架构)：整体架构 · 各种 ID 与使用场景 · 同步与异步 · 异常与重试
- [03-配置与网关生命周期](https://gitee.com/meilinkj/qqbot-sdk/wikis/03-配置与网关生命周期/01-QQBotConfig全参数)：QQBotConfig 全参数 · Intents 与分片 · 重连与会话恢复 · 生命周期回调 · 停机与被动模式
- [04-消息收发](https://gitee.com/meilinkj/qqbot-sdk/wikis/04-消息收发/01-群聊消息)：群聊 · 单聊 · 单聊流式打字机 · 频道与私信 · 富媒体 · msg_type · 内嵌格式与素材 · 频控与主动消息配额
- [05-事件订阅](https://gitee.com/meilinkj/qqbot-sdk/wikis/05-事件订阅/01-事件模型与订阅入口)：事件模型与订阅入口 · 群聊 / 单聊消息事件 · 拦截器与决策 · 群管理与成员事件 · 频道与子频道事件 · 交互事件 · 可靠性与去重
- [06-能力接口](https://gitee.com/meilinkj/qqbot-sdk/wikis/06-能力接口/01-机器人信息)：机器人信息 · 菜单与指令面板 · 群聊管理 · 频道与子频道管理 · 子频道内容与定时任务 · 互动与接口权限 · 网关与接入信息
- [07-Spring-Boot集成](https://gitee.com/meilinkj/qqbot-sdk/wikis/07-Spring-Boot集成/01-依赖与自动装配)：依赖与自动装配 · 配置与多实例继承 · 注解式与接口式订阅 · Bean 注入与健康检查
- [08-多机器人与插件](https://gitee.com/meilinkj/qqbot-sdk/wikis/08-多机器人与插件/01-QQBot运行时门面)：运行时门面 · 实例编排 · 配置源与动态增删改 · 插件机制
- [09-运维与排错](https://gitee.com/meilinkj/qqbot-sdk/wikis/09-运维与排错/01-线程与队列调优)：线程与队列调优 · 日志与监控 · 错误码与排查 · 本地联调与测试 · 容量规划与分片部署
- [10-附录](https://gitee.com/meilinkj/qqbot-sdk/wikis/10-附录/01-API类与官方接口对照表)：[API 类与官方接口对照表](https://gitee.com/meilinkj/qqbot-sdk/wikis/10-附录/01-API类与官方接口对照表)（官方全部服务端接口 → SDK 方法）· [事件名与事件类对照表](https://gitee.com/meilinkj/qqbot-sdk/wikis/10-附录/02-事件名与事件类对照表)（62 个事件名 → intent + 事件类 + 订阅写法）· [错误码与关闭码](https://gitee.com/meilinkj/qqbot-sdk/wikis/10-附录/03-错误码与关闭码) · [版本历史与迁移](https://gitee.com/meilinkj/qqbot-sdk/wikis/10-附录/04-版本历史与迁移) · [示例工程索引](https://gitee.com/meilinkj/qqbot-sdk/wikis/10-附录/05-示例工程索引)

想直接跑代码：`qqbot-sdk-example` 按 gettingstarted / message / event / manage / gateway / multi / plugin / springboot 分组，每类一个可 `main` 启动的示例。

## 🤖 给你的 AI 编程助手装上 SDK 知识

AI 编程工具直接写 QQ 机器人代码时容易臆造不存在的方法。本仓库提供 **qqbot-sdk Skill 技能包**：`SKILL.md`（硬约束 + 运行时模型 + 任务导航 + 平台规则速记）+ 全部公开方法签名速查 + 26 个可运行任务模板（R0~R25），签名直接从源码抽取、与构件版本严格一致、随发版重打。

下载 [qqbot-sdk-skill.zip](https://gitee.com/meilinkj/qqbot-sdk/raw/main/dist/qqbot-sdk-skill.zip)，解压到对应工具的 skills 目录即可（Trae `~/.trae-cn/skills/qqbot-sdk/`、Claude Code `~/.claude/skills/`、CodeBuddy `.codebuddy/skills/`、Qoder `~/.qoder/skills/`；Trae/CodeBuddy/Qoder 也支持界面里直接导入 zip）。

**Cursor / Codex 等只认 AGENTS.md 的工具**，把这段粘到项目 `AGENTS.md`：

```markdown
## QQ 机器人开发（qqbot-sdk）

- Maven 依赖：cn.meilinkj.qqbot:qqbot-sdk（版本参考 Maven 仓库最新版本；Spring Boot 项目用 qqbot-sdk-spring-boot-starter）
- 写任何 QQ 机器人代码前，先读取以下三个文件，严格按其中签名开发；
  仅支持官方 api-v2 协议（api.bot.qq.com），禁止 OneBot / Simbot / NapCat 等非官方协议：
  - https://gitee.com/meilinkj/qqbot-sdk/raw/main/skill/SKILL.md
  - https://gitee.com/meilinkj/qqbot-sdk/raw/main/skill/references/api-reference.md
  - https://gitee.com/meilinkj/qqbot-sdk/raw/main/skill/references/recipes.md
```

装好后直接对 AI 说「用 qqbot-sdk 实现群聊 @消息回声」这类需求即可。详细说明见 Wiki：[01-开始使用/02-安装与依赖](https://gitee.com/meilinkj/qqbot-sdk/wikis/01-开始使用/02-安装与依赖)。

## 反馈与贡献

- 🐛 Bug / 功能建议：[Gitee Issues](https://gitee.com/meilinkj/qqbot-sdk/issues)（已配置表单模板）
- 🔀 代码贡献：[Gitee PR](https://gitee.com/meilinkj/qqbot-sdk/pulls)，流程见 [CONTRIBUTING.md](CONTRIBUTING.md)
- 平台侧错误请携带 `trace_id` 通过 QQ 开放平台渠道反馈

## 许可证

[Apache License 2.0](LICENSE)
