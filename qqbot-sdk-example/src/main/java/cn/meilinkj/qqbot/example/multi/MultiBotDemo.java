package cn.meilinkj.qqbot.example.multi;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.example.plugin.BlacklistPlugin;
import cn.meilinkj.qqbot.example.plugin.EchoPlugin;
import cn.meilinkj.qqbot.example.support.BotEnv;
import cn.meilinkj.qqbot.plugin.QQBotPlugin;
import cn.meilinkj.qqbot.runtime.InMemoryQQBotConfigSource;
import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotDefinition;
import cn.meilinkj.qqbot.runtime.QQBotManager;
import cn.meilinkj.qqbot.runtime.QQBotManagerListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * 【多机器人】一台主力 + 一台备机 + 插件热插拔 + 运行期改配置，不重启进程。
 *
 * <p>看点：</p>
 * <ul>
 *   <li>{@link QQBotManager} 按配置源建实例；配置源一变就走 {@code sync}，
 *       新增/更新/删除实例，返回的 {@link QQBotManager.Diff} 告诉你动了哪几台；</li>
 *   <li>备机 {@code passive=true}：网关照连、生命周期照报，业务事件直接丢弃，
 *       主备互换只需要翻一个开关；</li>
 *   <li>插件按 {@code order()} 排队：黑名单（10）先判定，命中后回声（100）收不到这条消息；</li>
 *   <li>事件自带来源实例，回复一律用 {@code event.bot().client()}，多台机器人不会串凭证。</li>
 * </ul>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=主力AppID
 * export QQBOT_MAIN_APP_SECRET=主力AppSecret
 * export QQBOT_BACKUP_APP_ID=备机AppID        # 可选，不配则只跑主力
 * export QQBOT_BACKUP_APP_SECRET=备机AppSecret
 * export QQBOT_DEMO_SWAP=true                 # 可选：20 秒后演示主备互换
 * mvn -o -pl qqbot-sdk-example exec:java -Dexec.mainClass=cn.meilinkj.qqbot.example.multi.MultiBotDemo
 * </pre>
 */
public final class MultiBotDemo {

    private static final Logger log = LoggerFactory.getLogger(MultiBotDemo.class);

    private MultiBotDemo() {
    }

    public static void main(String[] args) throws InterruptedException {
        InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource();
        source.put(definition("main", BotEnv.config("main"), false));

        String backupId = BotEnv.optional("QQBOT_BACKUP_APP_ID");
        String backupSecret = BotEnv.optional("QQBOT_BACKUP_APP_SECRET");
        boolean hasBackup = backupId != null && backupSecret != null;
        if (hasBackup) {
            source.put(definition("backup", QQBotConfig.builder(backupId, backupSecret).build(), true));
        }

        CountDownLatch exit = new CountDownLatch(1);
        try (QQBotManager manager = new QQBotManager()) {
            // 实例加入时先装插件，再连网关：连接建立那一刻订阅与拦截规则已全部就位
            manager.addListener(new QQBotManagerListener() {
                @Override
                public void onBotAdded(QQBot bot) {
                    installPlugins(bot);
                    watchGateway(bot);
                }

                @Override
                public void onBotRemoved(QQBot bot) {
                    log.info("[{}] 实例已卸载（插件已停装、网关已释放）", bot.name());
                }
            });
            manager.attach(source);
            manager.startAll();

            log.info("已启动机器人：{}", manager.names());
            log.info("\n{}", manager.describe());

            if (hasBackup && "true".equalsIgnoreCase(BotEnv.optional("QQBOT_DEMO_SWAP"))) {
                swapAfterSeconds(manager, source, 20);
            }

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("收到退出信号，正在关闭 {} 台机器人…", manager.names());
                manager.close();
                exit.countDown();
            }, "qqbot-shutdown"));

            exit.await();
        }
    }

    /** 插件按功能整体装卸：停装不清空登记，卸载才撤销，运行期随时可切。 */
    private static void installPlugins(QQBot bot) {
        List<QQBotPlugin> plugins = List.of(new BlacklistPlugin(), new EchoPlugin());
        for (QQBotPlugin plugin : plugins) {
            try {
                bot.plugins().register(plugin);
            } catch (IllegalStateException e) {
                log.warn("[{}] 插件 {} 未安装：{}", bot.name(), plugin.id(), e.getMessage());
            }
        }
        // bot.plugins().disable("echo");     // 关开关：登记还在，只是不再派发
        // bot.plugins().enable("echo");
        // bot.plugins().unregister("echo");  // 卸载：本插件的登记全部撤销
        // bot.plugins().list();              // 诊断：装了哪些、状态与顺序
    }

    private static void watchGateway(QQBot bot) {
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
                log.error("[{}] 网关不可恢复错误 code={}：{}（修复后需显式 bot.start()）",
                        bot.name(), code, message);
            }

            @Override
            public void onShutdown() {
                log.info("[{}] 网关已停止", bot.name());
            }
        });
    }

    /**
     * 演示运行期改配置：改的是配置源，{@code attach} 过的外层管理器收到通知后自己算 diff。
     * 判定依据是 {@code QQBotDefinition.equals}（内部含 {@code QQBotConfig} 全字段），
     * 所以只有真正变了的字段才会触发那台实例的重建，其余实例保持连接不动。
     */
    private static void swapAfterSeconds(QQBotManager manager, InMemoryQQBotConfigSource source, int seconds) {
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(seconds * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            List<QQBotDefinition> swapped = new ArrayList<>();
            source.load().forEach(definition -> swapped.add(
                    QQBotDefinition.builder(definition.name(), definition.config())
                            .autoStart(true)
                            .passive(!definition.passive())   // 主备互换：只翻这一个开关
                            .tag("role", definition.passive() ? "primary" : "backup")
                            .build()));
            source.replaceAll(swapped);
            // 未挂配置源时也可以手动同步并拿到差异：
            // QQBotManager.Diff diff = manager.sync(swapped);
            // log.info("新增={} 更新={} 删除={} 未变={}", diff.added(), diff.updated(), diff.removed(), diff.unchanged());
            log.info("主备互换后的清单：{}", manager.names());
            log.info("\n{}", manager.describe());
        }, "qqbot-demo-swap");
        thread.setDaemon(true);
        thread.start();
    }

    private static QQBotDefinition definition(String name, QQBotConfig config, boolean passive) {
        return QQBotDefinition.builder(name, config)
                // 由 demo 自己调用 startAll()，方便先看清插件装配结果再连网关
                .autoStart(false)
                .passive(passive)
                .tag("role", passive ? "backup" : "primary")
                .build();
    }
}
