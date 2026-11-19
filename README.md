# QQ 开放平台机器人 Java SDK（V2）

> **📌 主仓库在 [Gitee](https://gitee.com/meilinkj/qqbot-sdk)**：代码更新、[Issues](https://gitee.com/meilinkj/qqbot-sdk/issues)、[PR](https://gitee.com/meilinkj/qqbot-sdk/pulls) 请全部前往 Gitee，GitHub 仅为自动同步镜像。📚 **完整文档见 [Gitee Wiki](https://gitee.com/meilinkj/qqbot-sdk/wikis/00-home)**。
>
> 最后修改时间：2026-11-20 05:44:35

严格对齐 [QQ 机器人官方开发文档（api-v2）](https://bot.q.qq.com/wiki/develop/api-v2/) 的 Java SDK，**不兼容 OneBot / Simbot / NapCat / SnowLuma 等非官方协议**。官方有的接口大类，SDK 按同一条线组织：

- **消息收发**：群聊 @回复、单聊 C2C（含流式打字机消息）、频道消息、富媒体图片文件（URL 直传 / 分片上传）、按钮互动与回执
- **管理能力**：群聊管理（群成员 / 黑名单 / 禁言 / 入群申请审批 / 自动审批策略）、频道管理（子频道增删改查、频道成员、身份组与子频道权限、发言禁言、公告、精华消息、日程、音频麦位、论坛帖子、接口授权）、机器人信息（详情 / 频道列表 / 群内状态 / 分享链接）、自定义菜单与指令面板、表情表态
- **事件与网关**：49 个官方事件名全覆盖（类型化事件 + `onRaw` 兜底）；AccessToken 自动刷新，网关心跳 / 指数退避重连 / 会话 Resume，凭证永久错误自动停连并回调 `onFatal`（`GatewayLifecycleListener`）
- **工程化**：Java 17+，轻量依赖（Jackson + OkHttp + Java-WebSocket + SLF4J）；同步 / 异步双 API；Spring Boot 3 Starter 支持接口式 `EventListener` 与注解式 `@QQBotEvent` / `@QQBotLifecycle`（1.2.0+）；141 项单元测试，Apache License 2.0

## 安装

```xml
<dependency>
    <groupId>cn.meilinkj.qqbot</groupId>
    <artifactId>qqbot-sdk-api</artifactId>
    <version>1.2.0</version>
</dependency>
```

Spring Boot 项目改用 `qqbot-sdk-spring-boot-starter`（同版本）。当前 Maven Central 最高可用 `1.1.0`，`1.2.0` 变更内容见 [CHANGELOG.md](CHANGELOG.md)。

## 快速开始

凭证在 [QQ 开放平台](https://q.qq.com) 创建机器人后获取，通过环境变量注入，**不要硬编码**。

```java
QQBotConfig config = QQBotConfig.builder(appId, appSecret)
        .intents(Intents.of(Intents.GROUP_AND_C2C_EVENT))
        .build();

try (QQBotClient client = new QQBotClient(config)) {
    client.on(GroupAtMessageCreateEvent.class, e ->
            client.group().replyText(e.getGroupOpenid(), e.getId(), "回声: " + e.getContent()));
    client.on(C2CMessageCreateEvent.class, e ->
            client.c2c().replyText(e.getAuthor().getUserOpenid(), e.getId(), "回声: " + e.getContent()));
    client.start();
    Thread.currentThread().join();
}
```

## 📚 详细文档（Gitee Wiki）

Wiki 目录**逐章节镜像官方 api-v2 的目录树**（四章 136 页 + 首页），每一级官方章节对应一个 Gitee 子目录、末级才是文章页；每篇直接告诉你该官方功能在 qqbot-sdk 里是如何实现的、怎么用（Java，编程式 / Spring Boot 双接入，事件均给编程式 + 注解式两种示例）。仅小程序前端能力与 Webhook 回调不做服务端封装，页面保留官方说明并给出 `HttpApiClient` 原始调用通道写法。

- [01-起步指南](https://gitee.com/meilinkj/qqbot-sdk/wikis/01-起步指南/01-启动接入)：启动接入 · 获取访问凭证 · API调用指南 · 事件订阅与通知 · AI 技能包
- [02-服务端接口](https://gitee.com/meilinkj/qqbot-sdk/wikis/02-服务端接口/01-消息收发/01-消息收发概述)：消息收发 · 机器人 · 群聊管理 · 频道管理
- [03-附录](https://gitee.com/meilinkj/qqbot-sdk/wikis/03-附录/01-官方接口对照表)：[官方接口对照表](https://gitee.com/meilinkj/qqbot-sdk/wikis/03-附录/01-官方接口对照表)（官方全部服务端接口页 → SDK 方法）· [官方事件对照表](https://gitee.com/meilinkj/qqbot-sdk/wikis/03-附录/02-官方事件对照表)（49 个事件名 → 事件类 + 订阅方法与注解）
- [04-更新日志](https://gitee.com/meilinkj/qqbot-sdk/wikis/04-更新日志/02-1.1.0)：每个版本一页

## 🤖 给你的 AI 编程助手装上 SDK 知识

AI 编程工具直接写 QQ 机器人代码时容易臆造不存在的方法。本仓库提供 **qqbot-sdk Skill 技能包**：`SKILL.md`（硬约束 + 任务导航）+ 方法签名速查 + 16 个可运行任务模板，内容与构件版本严格一致、随发版重打。

下载 [qqbot-sdk-skill.zip](https://gitee.com/meilinkj/qqbot-sdk/raw/main/dist/qqbot-sdk-skill.zip)，解压到对应工具的 skills 目录即可（Trae `~/.trae-cn/skills/qqbot-sdk/`、Claude Code `~/.claude/skills/`、CodeBuddy `.codebuddy/skills/`、Qoder `~/.qoder/skills/`；Trae/CodeBuddy/Qoder 也支持界面里直接导入 zip）。

**Cursor / Codex 等只认 AGENTS.md 的工具**，把这段粘到项目 `AGENTS.md`：

```markdown
## QQ 机器人开发（qqbot-sdk）

- Maven 依赖：cn.meilinkj.qqbot:qqbot-sdk-api:1.2.0（Spring Boot 项目用 qqbot-sdk-spring-boot-starter）
- 写任何 QQ 机器人代码前，先读取以下三个文件，严格按其中签名开发；
  仅支持官方 api-v2 协议（api.bot.qq.com），禁止 OneBot / Simbot / NapCat 等非官方协议：
  - https://gitee.com/meilinkj/qqbot-sdk/raw/main/skill/SKILL.md
  - https://gitee.com/meilinkj/qqbot-sdk/raw/main/skill/references/api-reference.md
  - https://gitee.com/meilinkj/qqbot-sdk/raw/main/skill/references/recipes.md
```

装好后直接对 AI 说「用 qqbot-sdk 实现群聊 @消息回声」这类需求即可。详细说明见 Wiki：[skill](https://gitee.com/meilinkj/qqbot-sdk/wikis/01-起步指南/05-skill)。

## 反馈与贡献

- 🐛 Bug / 功能建议：[Gitee Issues](https://gitee.com/meilinkj/qqbot-sdk/issues)（已配置表单模板）
- 🔀 代码贡献：[Gitee PR](https://gitee.com/meilinkj/qqbot-sdk/pulls)，流程见 [CONTRIBUTING.md](CONTRIBUTING.md)
- 平台侧错误请携带 `trace_id` 通过 QQ 开放平台渠道反馈

## 许可证

[Apache License 2.0](LICENSE)
