# 贡献指南

> 最后修改时间：2026-12-07 23:23:22

感谢关注 QQ 开放平台机器人 Java SDK！

## 核心原则

1. **官方文档是唯一依据**：所有接口路径、字段、opcode、intents、错误码必须与
   [官方开发文档](https://bot.q.qq.com/wiki/develop/api-v2/) 一致。
   新增或修改能力前，先定位官方文档对应接口，再实现代码，并同步更新 Javadoc 文档链接、枚举与 README。
2. **禁止**兼容非官方协议（OneBot / Simbot / NapCat 等）、硬编码密钥、写死测试账号、耦合第三方机器人框架。
3. 保持轻量依赖：`qqbot-sdk`（core 与 api 同一构件）仅 Jackson 3（`tools.jackson`，BOM `tools.jackson:jackson-bom`）/ OkHttp / Java-WebSocket / SLF4J。
   Jackson 3 的 core 与 databind 包名是 `tools.jackson.*`，但**注解仍复用 Jackson 2 的 `com.fasterxml.jackson.annotation`**（`@JsonProperty` / `@JsonInclude` / `@JsonIgnore` 不换包名），
   两套 Jackson 因包名不同可与下游的 Jackson 2 共存。

## 开发流程

主仓库在 Gitee（<https://gitee.com/meilinkj/qqbot-sdk>），GitHub 为自动同步镜像，不接受反馈与 PR。

```bash
git clone https://gitee.com/meilinkj/qqbot-sdk.git
cd qqbot-sdk
mvn clean install   # 编译 + 单元测试（Java 17+）
```

- 提交前确保 `mvn clean install` 全部通过。
- 新功能需附带单元测试；协议类测试的断言值请注明官方文档出处。
- 公开 API 有增减 / 签名变化时，重新生成 AI Skill 的签名速查并重打技能包：
  `python3 scripts/gen-api-reference.py . > skill/references/api-reference.md`（直接从源码抽取，勿手改签名），
  再运行 `scripts/build-skill-package.sh` 生成 `dist/qqbot-sdk-skill-<版本>.zip` 与稳定别名 `dist/qqbot-sdk-skill.zip`；
  版本号取 `skill/SKILL.md` 的「技能包版本」一行，升级 SDK 接口形态时同步改它。
- 代码风格：显式 `@JsonProperty` snake_case 映射、流式 setter、SLF4J 日志（禁止 `System.out`）。
- Jackson 注解只用 `com.fasterxml.jackson.annotation` 那一套；`@JsonSerialize` / `@JsonDeserialize` / `@JsonNaming` / `@JsonPOJOBuilder` 这类 **databind 自带注解**在 Jackson 3 里位于 `tools.jackson.databind.annotation`，
  若误写旧的 `com.fasterxml.jackson.databind.annotation` 包名，下游只要 classpath 上还有 Jackson 2 databind 就**能编译通过但被 Jackson 3 静默忽略**，没有任何报错。
- 每个接口 / 枚举 / 关键方法的 Javadoc 附官方文档锚点链接，并且**分清两条线**：接口方法首行写「官方：HTTP方法 路径（官方中文名）」，事件类首行写「官方事件名 + 事件页」；`Intents.XXX` 是订阅开关不是事件名，不要混用。
- 文档只写**当前版本的正确用法**，不写"从旧版本怎么升级 / 旧地址迁移 / 兼容别名"这类历史包袱说明；版本沿革写进 `CHANGELOG.md`，并同步到 Wiki 的 `10-附录/04-版本历史与迁移.md`。
- Wiki（`qqbot-sdk-wiki` 仓库）页面为**无时间戳、无相关页面、无上下章导航**的简洁版式：正文只保留 H1 标题 + 简短导语 + 功能小节（官方定义 → SDK 实现 → 示例 → 注意）。目录按主题分十章（`01-开始使用` … `10-附录`）加首页 `00-home.md`，每章一个 Gitee 子目录、页面文件名带 `NN-` 两位序号前缀；**每篇消息 / 事件文章必须同时给编程式 `client.bus().on(事件类).register(...)` 与注解式 `@QQBotListener` 两种示例**，回复事件统一写 `event.bot().client()...` 以免多实例串凭证；未封装的官方能力保留页面并标注"SDK 未封装 + `HttpApiClient` 原始调用通道"。本仓库根目录的 `README.md` / `CHANGELOG.md` / `CONTRIBUTING.md` 里的「最后修改时间」是手写的，改动后要同步改成当前时间（精确到秒）。

## 提交与 PR

- Commit message 使用简洁的祈使句，说明"为什么"。
- PR 请提交到 [Gitee 主仓库](https://gitee.com/meilinkj/qqbot-sdk/pulls)，描述：对应的官方文档链接、变更内容、测试方式。
- Bug 报告与功能建议请到 [Gitee Issues](https://gitee.com/meilinkj/qqbot-sdk/issues) 提交（Issue 表单模板位于仓库 `.gitee/ISSUE_TEMPLATE/`），附上 `trace_id`（HTTP 响应头 `X-Tps-trace-ID` 或响应体 `trace_id`）便于平台排查。

## 发布（Maintainer）

`release` profile 启用 source / javadoc / gpg / central-publishing 插件：

1. `~/.m2/settings.xml` 配置：

```xml
<server>
  <id>central</id>
  <username><!-- Central Portal token username --></username>
  <password><!-- Central Portal token password --></password>
</server>
```

2. 准备 GPG 密钥（`gpg --gen-key` 并上传公钥到公共密钥服务器）。
3. 执行：

```bash
mvn clean deploy -Prelease
```

默认 `autoPublish=true`，`mvn clean deploy -Prelease` 校验通过后**直接发布到中央仓库，不可撤回**；
若想保留人工闸门，临时加 `-DautoPublish=false`（插件里该参数的用户属性就是 `${autoPublish}`）覆盖 pom 配置，
产物会以 Draft 形式留在 [Central Portal](https://central.sonatype.com) 等你手动确认。
发布范围只有 `qqbot-sdk-parent` / `qqbot-sdk` / `qqbot-sdk-spring-boot-starter`
三个构件；`qqbot-sdk-example` 由 `excludeArtifacts` 排除，不会上传到中央仓库。

## 许可证

贡献的代码将以 [Apache License 2.0](LICENSE) 发布。