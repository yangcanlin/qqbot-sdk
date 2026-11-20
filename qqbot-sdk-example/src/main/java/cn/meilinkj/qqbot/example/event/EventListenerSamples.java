package cn.meilinkj.qqbot.example.event;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.event.Decision;
import cn.meilinkj.qqbot.core.event.DecisionHandle;
import cn.meilinkj.qqbot.core.event.EventContext;
import cn.meilinkj.qqbot.core.event.EventType;
import cn.meilinkj.qqbot.core.event.QQBotEventHandler;
import cn.meilinkj.qqbot.core.event.QQBotHandle;
import cn.meilinkj.qqbot.core.event.message.C2CMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupMessageCreateEvent;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;

/**
 * 【事件订阅】总线登记方式全覆盖：类型化订阅、合并订阅、顺序、分区串行、拦截器、待决判定、
 * 善后线程、原始事件兜底、句柄开关，以及去重与分发统计。
 *
 * <p>分发顺序固定为：<b>去重（0 号拦截器）→ 拦截器链 → 处理器 → 原始监听</b>。
 * 拦截器拦下后，后面两级都收不到这条事件。</p>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.event.EventListenerSamples
 * </pre>
 */
public final class EventListenerSamples {

    /** 上下文属性键：拦截器写给处理器看的放行原因。 */
    private static final String ATTR_REASON = "audit.reason";

    private static final Logger log = LoggerFactory.getLogger(EventListenerSamples.class);

    private EventListenerSamples() {
    }

    public static void main(String[] args) throws InterruptedException {
        QQBotConfig config = BotEnv.config("main");
        CountDownLatch exit = new CountDownLatch(1);

        try (QQBotClient client = new QQBotClient(config)) {
            // 1) 最常用：一个事件类型 + 一个 lambda 处理器
            client.bus().on(GroupAtMessageCreateEvent.class)
                    .register(event -> log.info("(1) 群@消息 bot={} content={}",
                            event.botName(), event.getContent()));

            // 2) 合并订阅：一条登记处理多种事件，同一事件最多命中一次
            client.bus().on(GroupMessageCreateEvent.class, C2CMessageCreateEvent.class)
                    .register((BotEvent event) -> log.info("(2) 合并订阅命中 event={} raw={}",
                            event.getEventType(), event.getRaw()));

            // 3) 顺序 + 分区串行：order 小的先跑；同群严格串行，不同群各走各的通道
            client.bus().on(GroupAtMessageCreateEvent.class)
                    .order(100)
                    .partitionByConversation()
                    .register(new AuditAwareHandler());

            // 4) 拦截器：同步定论。block 之后的处理器与原始监听都收不到本事件
            client.bus().intercept(GroupAtMessageCreateEvent.class)
                    .order(10)
                    .failClosed(true)
                    .register((event, ctx) -> {
                        if (event.getContent() != null && event.getContent().contains("屏蔽")) {
                            return Decision.block("内容含敏感词");
                        }
                        ctx.put(ATTR_REASON, "内容放行");
                        return Decision.proceed();
                    });

            // 5) 待决判定：结论来自别的线程；待决期间当前分区通道被占用，
            //    超过 decisionTimeoutMs（默认 2000ms）按 failClosed 取向定论
            client.bus().intercept(GroupAtMessageCreateEvent.class)
                    .order(20)
                    .partitionKey(GroupAtMessageCreateEvent::getGroupOpenid)
                    .failClosed(true)
                    .register((event, ctx) -> {
                        DecisionHandle handle = new DecisionHandle();
                        Thread checker = new Thread(() -> {
                            if (remoteBlacklistAllows(event)) {
                                handle.proceed();
                            } else {
                                handle.block("远端黑名单命中");
                            }
                        }, "remote-blacklist-check");
                        checker.setDaemon(true);
                        checker.start();
                        return Decision.pending(handle);
                    });

            // 6) 提前放行，把慢工作挪到善后线程，别占着分区通道
            client.bus().intercept(C2CMessageCreateEvent.class)
                    .register((event, ctx) -> {
                        DecisionHandle handle = new DecisionHandle();
                        handle.proceed();
                        ctx.runLater(() -> log.info("(6) 善后线程落库 msgId={} 本事件已耗时={}ms",
                                event.getId(), ctx.elapsedMillis()));
                        return Decision.pending(handle);
                    });

            // 7) 原始事件兜底：官方新增事件尚未建模时，按事件名直接取事件体 d
            client.bus().onRaw("GROUP_ADD_ROBOT", node -> log.info("(7) 机器人进群（原始事件）{}", node));

            // 8) 句柄：运行期随时停/撤，不需要重启进程
            QQBotHandle noisy = client.bus().on(GroupMessageCreateEvent.class)
                    .register(event -> log.debug("(8) 群普通消息 content={}", event.getContent()));

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                noisy.setEnabled(false);
                noisy.close();
                log.info("总线统计 {}", client.bus().stats());
                log.info("去重统计 checked={} duplicated={}",
                        client.bus().dedupe().checked(), client.bus().dedupe().duplicated());
            }, "qqbot-demo-report"));

            // 启动前自检：订阅的事件需要哪个 Intents 位，漏配是收不到事件的（不是 SDK 的 bug）
            log.info("GROUP_AT_MESSAGE_CREATE 需要 Intents={}", EventType.GROUP_AT_MESSAGE_CREATE.getIntent());
            log.info("登记清单：\n{}", client.bus().describe());

            Runtime.getRuntime().addShutdownHook(new Thread(exit::countDown, "qqbot-demo-exit"));
            client.start();
            log.info("已连接，去群里 @机器人 说句话；Ctrl+C 退出");
            exit.await();
        }
    }

    /**
     * 需要在处理器里读 {@link EventContext}（跨登记传信息、看耗时）时，
     * 实现 {@link QQBotEventHandler} 的双参数重载——lambda 只能拿到事件本身。
     */
    private static final class AuditAwareHandler implements QQBotEventHandler<GroupAtMessageCreateEvent> {

        @Override
        public void onEvent(GroupAtMessageCreateEvent event) {
            // 只关心事件本身时实现这个即可；框架默认调用它
        }

        @Override
        public void onEvent(GroupAtMessageCreateEvent event, EventContext ctx) {
            String reason = ctx.get(ATTR_REASON);
            log.info("(3) 回声 group={} 拦截链结论={} 分发耗时={}ms",
                    event.getGroupOpenid(), reason, ctx.elapsedMillis());
        }
    }

    /** 模拟一次耗时远端校验：真实场景换成 HTTP 调用，注意别拖满待决超时。 */
    private static boolean remoteBlacklistAllows(GroupAtMessageCreateEvent event) {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        return event.getContent() == null || !event.getContent().contains("禁止");
    }
}
