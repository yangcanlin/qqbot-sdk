# qqbot-sdk-example 示例导航

按主题分组的可运行示例。凭证一律从环境变量读，群 ID / 用户 ID / 文件路径这类目标参数从命令行传，
代码里不留任何真实值，也不会把凭证写进配置文件提交。

## 目录结构

```text
cn.meilinkj.qqbot.example
├── gettingstarted   快速上手
│   └── HelloGroupBot              群@回声 + 单聊回声 + 生命周期回调（第一个机器人）
├── message          消息收发
│   ├── GroupMessageSamples        发消息、内嵌格式（@人/@全体/指令）、富媒体、Markdown 模板
│   ├── C2CStreamSample            单聊流式打字机（分片续写 + 输入中提示）
│   └── RichMediaSamples           群富媒体三种上传姿势 + 频道 multipart 直传图片
├── event            事件订阅
│   └── EventListenerSamples       类型化/合并订阅、顺序、分区串行、拦截器、待决、原始事件、句柄开关
├── manage           管理与配置接口
│   ├── GroupManageSamples         群信息、成员翻页、禁言、黑名单、入群申请审批（子命令式）
│   └── MenuAndPanelSamples        机器人信息、群内状态、分享链接、自定义菜单、指令面板
├── gateway          连接与运维
│   └── GatewayStatusWatch         状态轮询：QQBotStatus + session/seq + 总线计数
├── multi            多机器人与插件
│   └── MultiBotDemo               主力 + 备机、插件热装卸、运行期改配置主备互换
├── plugin           插件实现（被 multi 与 springboot 复用）
│   ├── EchoPlugin                 回声（按会话串行）
│   └── BlacklistPlugin            黑名单拦截（failClosed）
├── springboot       Spring Boot 集成
│   ├── SpringBootEchoApplication  入口：application.yml 配 qqbot.bots.*，无需手写客户端
│   ├── listener/                  注解式（@QQBotListener/@QQBotInterceptor）与接口式（QQBotEventHandler）
│   ├── lifecycle/                 注解式生命周期回调（@QQBotLifecycle）
│   └── config/                    QQBotPlugin Bean 装配 + 接口式 GatewayLifecycleListener 挂载桥
└── support          示例公共支撑
    └── BotEnv                     环境变量取凭证、命令行取参数
```

## 环境变量约定

```text
QQBOT_MAIN_APP_ID / QQBOT_MAIN_APP_SECRET        主力实例（必填）
QQBOT_BACKUP_APP_ID / QQBOT_BACKUP_APP_SECRET    备机实例（只有 MultiBotDemo 用，可选）
QQBOT_DEMO_SWAP=true                             MultiBotDemo：20 秒后演示主备互换
```

## 怎么跑

先确保 SDK 与 starter 已装进本地仓库（改过源码后重跑一次即可）：

```bash
mvn -o -B -DskipTests install
```

再跑具体某个示例（`-Dexec.mainClass` 换成上表里的类名，参数用 `-Dexec.args` 传，空格分隔）：

```bash
export QQBOT_MAIN_APP_ID=你的AppID
export QQBOT_MAIN_APP_SECRET=你的AppSecret

# 1) 第一个机器人：连上网关后在群里 @机器人 说话，Ctrl+C 退出
mvn -o -B -pl qqbot-sdk-example exec:java \
  -Dexec.mainClass=cn.meilinkj.qqbot.example.gettingstarted.HelloGroupBot

# 2) 发一条群消息
mvn -o -B -pl qqbot-sdk-example exec:java \
  -Dexec.mainClass=cn.meilinkj.qqbot.example.message.GroupMessageSamples \
  -Dexec.args="群open_id"

# 3) 群管理：查群信息 / 拉成员 / 禁言 10 分钟
mvn -o -B -pl qqbot-sdk-example exec:java \
  -Dexec.mainClass=cn.meilinkj.qqbot.example.manage.GroupManageSamples \
  -Dexec.args="群open_id info"

# 4) Spring Boot 版（读 src/main/resources/application.yml）
mvn -o -B -pl qqbot-sdk-example exec:java \
  -Dexec.mainClass=cn.meilinkj.qqbot.example.springboot.SpringBootEchoApplication
```

完全离线的机器上 `exec-maven-plugin` 自身可能没缓存过依赖，改用 `java -cp` 直跑，效果一样：

```bash
mvn -o -B -pl qqbot-sdk-example dependency:build-classpath \
  -Dmdep.outputFile=/tmp/qqbot-example-cp.txt -Dmdep.includeScope=runtime
cd qqbot-sdk-example
java -cp "target/classes:$(cat /tmp/qqbot-example-cp.txt)" \
  cn.meilinkj.qqbot.example.gettingstarted.HelloGroupBot
```

只验证 Spring 装配是否通得过（不连平台、不发消息）：

```bash
QQBOT_MAIN_APP_ID=fake QQBOT_MAIN_APP_SECRET=fake java -cp "target/classes:$(cat /tmp/qqbot-example-cp.txt)" \
  cn.meilinkj.qqbot.example.springboot.SpringBootEchoApplication \
  --qqbot.attach-at-startup=false --spring.main.banner-mode=off
```

## 跑之前需要知道的

- **Intents**：示例默认订阅 `GROUP_AND_C2C_EVENT`（`1<<25`）。收不到事件多半是平台侧没开对应权限或
  没在群里@机器人，不是 SDK 的问题。
- **群管理接口要群管理员身份**：禁言、入群申请审批、批量移除这类操作，机器人不是管理员时返回
  `err_code=40011030`；群基本信息 `11253` 是白名单没开通。
- **`MultiBotDemo` 的备机**：`passive=true` 的实例照样连接、照样报生命周期，但业务事件被丢弃，
  所以备机的回声不会回复——这是设计，不是 bug。
- **发消息不是幂等的**：网络超时后的重试可能造成重复消息，可靠性敏感的场景把 `maxRetries` 调小。

对应文档见 wiki `01-开始使用/03-五分钟跑通第一个机器人.md`。
