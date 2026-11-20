package cn.meilinkj.qqbot.example.springboot.lifecycle;

import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotStatus;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent;
import cn.meilinkj.qqbot.spring.annotation.QQBotLifecycle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 注解式网关生命周期订阅（Spring Boot 版）。
 *
 * <p>回调跑在网关调度线程上，必须尽快返回：要落库、发通知就去丢给业务线程池。
 * 备机（{@code passive=true}）同样会收到这些回调，只是业务事件被丢弃，
 * 所以主备切换的判定依据是这里，而不是"有没有收到消息"。</p>
 */
@Component
public class GatewayHealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(GatewayHealthIndicator.class);

    /** 给健康检查/告警用的一张最简连接表。 */
    private final AtomicBoolean anyConnected = new AtomicBoolean(false);

    /** 第二个参数给来源实例：多台机器人时用来区分是谁连上/掉线。 */
    @QQBotLifecycle
    public void onConnected(GatewayLifecycleEvent.Connected connected, QQBot bot) {
        anyConnected.set(true);
        log.info("[{}] 网关就绪 session={} resumed={}，当前状态={}",
                bot.name(), connected.sessionId(), connected.resumed(), bot.status());
    }

    @QQBotLifecycle
    public void onReconnecting(GatewayLifecycleEvent.Reconnecting reconnecting) {
        log.warn("第 {} 次退避重连将在 {}ms 后发起，方式={}",
                reconnecting.attempt(), reconnecting.delayMs(), reconnecting.mode());
    }

    /**
     * 不可恢复错误：SDK 已停止重连，不会自愈。
     * 这里必须打"打电话级"告警，人工修复凭证或平台权限后再显式 {@code bot.start()}。
     */
    @QQBotLifecycle({GatewayLifecycleEvent.Fatal.class, GatewayLifecycleEvent.Shutdown.class})
    public void onStopped(GatewayLifecycleEvent event, QQBot bot) {
        anyConnected.set(false);
        if (event instanceof GatewayLifecycleEvent.Fatal fatal) {
            log.error("[{}] 网关不可恢复错误 code={} message={}，状态={}",
                    bot.name(), fatal.code(), fatal.message(), bot.status());
        } else {
            log.info("[{}] 网关已停止（shutdown）", bot.name());
        }
    }

    public boolean isAnyConnected() {
        return anyConnected.get();
    }

    /** 展示状态机读法：FATAL 与 STOPPED 都不会自动恢复。 */
    public static boolean needsManualRecover(QQBot bot) {
        QQBotStatus status = bot.status();
        return status == QQBotStatus.FATAL || status == QQBotStatus.STOPPED;
    }
}
