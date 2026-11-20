package cn.meilinkj.qqbot.example.gateway;

import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.example.support.BotEnv;
import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 【运维观测】一条状态轮询：连接状态、session/seq、事件总线计数，全部来自 SDK 现成的只读接口。
 *
 * <p>健康检查的判定顺序建议照这里写：<b>先看 {@code bot.status()}，再看网关与总线计数</b>。
 * {@code status} 由生命周期回调驱动，随时可读；{@code FATAL} 与 {@code STOPPED} 都不会自愈，
 * 只能人工修复后显式 {@code start()}。</p>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java -Dexec.mainClass=cn.meilinkj.qqbot.example.gateway.GatewayStatusWatch
 * </pre>
 */
public final class GatewayStatusWatch {

    private static final Logger log = LoggerFactory.getLogger(GatewayStatusWatch.class);

    private final AtomicInteger reconnects = new AtomicInteger();

    public static void main(String[] args) throws InterruptedException {
        new GatewayStatusWatch().run();
    }

    private void run() throws InterruptedException {
        CountDownLatch exit = new CountDownLatch(1);
        ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "qqbot-watchdog");
            thread.setDaemon(true);
            return thread;
        });

        try (QQBot bot = QQBot.of("main", BotEnv.config("main"))) {
            bot.client().onGatewayLifecycle(new GatewayLifecycleListener() {
                @Override
                public void onConnected(String sessionId, boolean resumed) {
                    log.info("网关就绪 session={} resumed={}（resumed=false 表示重新 IDENTIFY，session 已作废）",
                            sessionId, resumed);
                }

                @Override
                public void onReconnecting(int attempt, long delayMs, String mode) {
                    reconnects.set(attempt);
                    log.warn("第 {} 次退避重连将在 {}ms 后发起，方式={}（attempt 不增长说明还没成功）",
                            attempt, delayMs, mode);
                }

                @Override
                public void onFatal(int code, String message) {
                    log.error("不可恢复错误 code={} message={}：已停连且不会自愈，修复后显式 bot.start()", code, message);
                }

                @Override
                public void onShutdown() {
                    log.info("网关已停止（shutdown）");
                }
            });

            bot.bus().on(GroupAtMessageCreateEvent.class)
                    .register(event -> log.info("收到群@消息：{}", event.getContent()));

            bot.start();
            watchdog.scheduleWithFixedDelay(() -> report(bot), 10, 10, TimeUnit.SECONDS);

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                watchdog.shutdownNow();
                // stop()：断开网关，保留会话与订阅，可再 start()
                // close()：卸载插件、断开网关并释放总线与 HTTP 资源（try-with-resources 已经会调）
                bot.stop();
                exit.countDown();
            }, "qqbot-shutdown"));

            exit.await();
        }
    }

    /** 一行健康快照：把它接到 /health 或监控探针里即可。 */
    private void report(QQBot bot) {
        QQBotStatus status = bot.status();
        QQBotEventBusStats stats = QQBotEventBusStats.of(bot);
        log.info("状态={} 活跃连接={} session={} lastSeq={} 重连={} | {}",
                status, bot.client().gateway().isConnected(), bot.client().gateway().getSessionId(),
                bot.client().gateway().getLastSeq(), reconnects.get(), stats);
        if (status.isTerminal()) {
            log.error("实例处于终态，需人工介入：{}", bot.describe());
        }
        if (stats.dropped() > 0) {
            log.error("出现事件丢弃 {} 条：处理器太慢或队列太小，考虑调大 event-threads / event-queue-capacity",
                    stats.dropped());
        }
    }

    /** 总线计数的薄封装，方便一行打印。 */
    private record QQBotEventBusStats(long submitted, long blocked, long dropped, int queued) {

        static QQBotEventBusStats of(QQBot bot) {
            var s = bot.bus().stats();
            return new QQBotEventBusStats(s.submitted(), s.blocked(), s.dropped(), s.queued());
        }
    }
}
