package cn.meilinkj.qqbot.example;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.core.gateway.Intents;
import cn.meilinkj.qqbot.example.plugin.BlacklistPlugin;
import cn.meilinkj.qqbot.example.plugin.EchoPlugin;
import cn.meilinkj.qqbot.plugin.QQBotPlugin;
import cn.meilinkj.qqbot.runtime.InMemoryQQBotConfigSource;
import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotDefinition;
import cn.meilinkj.qqbot.runtime.QQBotManager;
import cn.meilinkj.qqbot.runtime.QQBotManagerListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * 2.0 多实例示例：一台主力 + 一台备机，功能以插件形式装上，插件在连接建立之前就绑定完成。
 *
 * <p>运行前用环境变量注入凭证（QQ 开放平台 <a href="https://q.qq.com">q.qq.com</a>，切勿写进代码提交）：</p>
 * <pre>
 * export QQBOT_MAIN_APP_ID=主力AppID
 * export QQBOT_MAIN_APP_SECRET=主力AppSecret
 * export QQBOT_BACKUP_APP_ID=备机AppID      # 可选，不配则只跑主力
 * export QQBOT_BACKUP_APP_SECRET=备机AppSecret
 * mvn -o -pl qqbot-sdk,qqbot-sdk-example -am compile exec:java
 * </pre>
 *
 * <p>看点：</p>
 * <ul>
 *   <li>{@link QQBotManager} 按配置源建实例，改配置即增删改实例，无需重启进程</li>
 *   <li>备机 {@code passive=true}：网关照连、生命周期照报，业务事件直接丢弃，主备互换只改一个开关</li>
 *   <li>插件按 {@code order} 排队：黑名单（10）先判定，命中后回声（100）收不到这条消息</li>
 *   <li>事件自带来源实例，回复用 {@code event.bot().client()}，多台机器人不会串凭证</li>
 * </ul>
 */
public final class EchoBotDemo {

    private static final Logger log = LoggerFactory.getLogger(EchoBotDemo.class);

    private EchoBotDemo() {
    }

    public static void main(String[] args) throws InterruptedException {
        String mainId = System.getenv("QQBOT_MAIN_APP_ID");
        String mainSecret = System.getenv("QQBOT_MAIN_APP_SECRET");
        if (isBlank(mainId) || isBlank(mainSecret)) {
            log.error("请先设置环境变量 QQBOT_MAIN_APP_ID 与 QQBOT_MAIN_APP_SECRET");
            System.exit(1);
        }

        InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource();
        source.put(definition("main", mainId, mainSecret, false));
        String backupId = System.getenv("QQBOT_BACKUP_APP_ID");
        String backupSecret = System.getenv("QQBOT_BACKUP_APP_SECRET");
        if (!isBlank(backupId) && !isBlank(backupSecret)) {
            source.put(definition("backup", backupId, backupSecret, true));
        }

        CountDownLatch exit = new CountDownLatch(1);
        try (QQBotManager manager = new QQBotManager()) {
            // 实例加入时先装插件，再连网关：连接建立那一刻订阅与拦截规则已全部就位
            manager.addListener(new QQBotManagerListener() {
                @Override
                public void onBotAdded(QQBot bot) {
                    installPlugins(bot);
                    bot.client().onGatewayLifecycle(new GatewayLifecycleListener() {
                        @Override
                        public void onConnected(String sessionId, boolean resumed) {
                            log.info("[{}] 网关就绪 session={} resumed={}", bot.name(), sessionId, resumed);
                        }

                        @Override
                        public void onReconnecting(int attempt, long delayMs, String mode) {
                            log.warn("[{}] 第 {} 次重连，{}ms 后发起，方式={}", bot.name(), attempt, delayMs, mode);
                        }

                        @Override
                        public void onFatal(int code, String message) {
                            log.error("[{}] 网关不可恢复错误 code={}：{}（修复后可 bot.start() 重启）",
                                    bot.name(), code, message);
                        }

                        @Override
                        public void onShutdown() {
                            log.info("[{}] 网关已停止", bot.name());
                        }
                    });
                }
            });
            manager.attach(source);
            manager.startAll();

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("收到退出信号，正在关闭 {} 台机器人…", manager.names());
                manager.close();
                exit.countDown();
            }, "qqbot-shutdown"));

            log.info("已启动机器人：{}", manager.names());
            log.info("\n{}", manager.describe());
            exit.await();
        }
    }

    private static void installPlugins(QQBot bot) {
        List<QQBotPlugin> plugins = List.of(new BlacklistPlugin(), new EchoPlugin());
        plugins.forEach(plugin -> {
            try {
                bot.plugins().register(plugin);
            } catch (IllegalStateException e) {
                log.warn("[{}] 插件 {} 未安装：{}", bot.name(), plugin.id(), e.getMessage());
            }
        });
        // 运行期随时停装，不需要重启：bot.plugins().disable("echo") / enable("echo") / unregister("echo")
    }

    private static QQBotDefinition definition(String name, String appId, String appSecret, boolean passive) {
        QQBotConfig config = QQBotConfig.builder(appId, appSecret)
                .intents(Intents.of(Intents.GROUP_AND_C2C_EVENT))
                .build();
        return QQBotDefinition.builder(name, config)
                // 由 demo 自己调用 startAll()，方便先看清插件装配结果再连网关
                .autoStart(false)
                .passive(passive)
                .tag("role", passive ? "backup" : "primary")
                .build();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
