package cn.meilinkj.qqbot.core.event;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.event.guild.GuildCreateEvent;
import cn.meilinkj.qqbot.core.event.guild.GuildEvent;
import cn.meilinkj.qqbot.core.event.guild.GuildUpdateEvent;
import cn.meilinkj.qqbot.core.gateway.Payload;
import cn.meilinkj.qqbot.core.util.JsonUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 事件内核行为套件（2.0+）：拦截链顺序与短路、异常取向、待决判定与超时、分区串行/并行、
 * 队列满丢弃、停机排空与残留丢弃，以及分发入口异常（构造/分区键）不得外溢。
 */
class QQBotEventKernelTest {

    private QQBotEventBus bus;

    @BeforeEach
    void setUp() {
        bus = newBus(2, 100, 2_000);
    }

    @AfterEach
    void tearDown() {
        bus.shutdown();
    }

    private static QQBotEventBus newBus(int threads, int capacity, long decisionTimeoutMs) {
        QQBotConfig config = QQBotConfig.builder("test-app", "test-secret")
                .eventThreads(threads)
                .eventQueueCapacity(capacity)
                .decisionTimeoutMs(decisionTimeoutMs)
                .build();
        return new QQBotEventBus(config, "kernel-test");
    }

    /** 只带一个分区键的事件探针，避免依赖具体业务事件字段。 */
    private static final class ProbeEvent extends BotEvent {
        private String key;

        ProbeEvent(String key) {
            this.key = key;
            setEventId("EV-" + key);
            setEventType("PROBE");
        }

        String getKey() {
            return key;
        }
    }

    private static boolean awaitUntil(BooleanSupplier condition, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            Thread.sleep(5);
        }
        return condition.getAsBoolean();
    }

    // ---------------------------------------------------------------- 拦截链

    @Test
    void interceptorChainRunsInOrderAndBlockShortCircuits() throws Exception {
        List<String> trace = new CopyOnWriteArrayList<>();
        AtomicInteger handled = new AtomicInteger();
        AtomicInteger rawSeen = new AtomicInteger();

        registerRecorder(trace, 10, Decision.proceed());
        registerRecorder(trace, 20, Decision.block("命中规则"));
        registerRecorder(trace, 30, Decision.proceed());
        bus.on(ProbeEvent.class).order(5).register(e -> handled.incrementAndGet());
        bus.onRaw("PROBE", node -> rawSeen.incrementAndGet());

        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(awaitUntil(() -> trace.size() >= 3, 3_000), "拦截链未执行完: " + trace);
        // 第 2 条拦下后不再往后走；after 钩子按已执行顺序倒序收尾
        assertEquals(List.of("pre10", "pre20", "after20", "after10"), trace);
        assertEquals(0, handled.get(), "拦下后处理器不应收到事件");
        assertEquals(0, rawSeen.get(), "拦下后原始监听不应收到事件");
        assertEquals(1, bus.stats().blocked());
    }

    @Test
    void handlerAndRawRunAfterInterceptorsInOrder() throws Exception {
        List<String> trace = new CopyOnWriteArrayList<>();
        registerRecorder(trace, 20, Decision.proceed());
        registerRecorder(trace, 10, Decision.proceed());
        bus.on(ProbeEvent.class).order(2).register(e -> trace.add("handler2"));
        bus.on(ProbeEvent.class).order(1).register(e -> trace.add("handler1"));
        bus.onRaw("PROBE", node -> trace.add("raw"));

        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(awaitUntil(() -> trace.size() >= 7, 3_000), "分发未跑完: " + trace);
        assertEquals(List.of("pre10", "pre20", "handler1", "handler2", "raw", "after20", "after10"), trace);
    }

    private void registerRecorder(List<String> trace, int order, Decision outcome) {
        bus.intercept(ProbeEvent.class).order(order).register(new QQBotEventInterceptor<ProbeEvent>() {
            @Override
            public Decision preHandle(ProbeEvent event, EventContext ctx) {
                trace.add("pre" + order);
                return outcome;
            }

            @Override
            public void after(ProbeEvent event, EventContext ctx) {
                trace.add("after" + order);
            }
        });
    }

    @Test
    void interceptorExceptionFailsOpenByDefault() throws Exception {
        AtomicInteger handled = new AtomicInteger();
        bus.intercept(ProbeEvent.class).register((e, ctx) -> {
            throw new IllegalStateException("规则库挂了");
        });
        bus.on(ProbeEvent.class).register(e -> handled.incrementAndGet());

        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(awaitUntil(() -> handled.get() == 1, 3_000), "拦截器异常默认应放行");
        assertEquals(0, bus.stats().blocked());
    }

    @Test
    void interceptorExceptionFailClosedBlocks() throws Exception {
        AtomicInteger handled = new AtomicInteger();
        CountDownLatch afterHook = new CountDownLatch(1);
        bus.intercept(ProbeEvent.class).failClosed(true).register(new QQBotEventInterceptor<ProbeEvent>() {
            @Override
            public Decision preHandle(ProbeEvent event, EventContext ctx) {
                throw new IllegalStateException("权限查询失败");
            }

            @Override
            public void after(ProbeEvent event, EventContext ctx) {
                afterHook.countDown();
            }
        });
        bus.on(ProbeEvent.class).register(e -> handled.incrementAndGet());

        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(afterHook.await(3, TimeUnit.SECONDS), "failClosed 拦下后应执行 after");
        assertEquals(0, handled.get(), "failClosed 拦截器异常应拦下事件");
        assertEquals(1, bus.stats().blocked());
    }

    // ---------------------------------------------------------------- 待决判定

    @Test
    void pendingResolvesEarlyWithoutTimeout() throws Exception {
        AtomicInteger handled = new AtomicInteger();
        bus.intercept(ProbeEvent.class).register((e, ctx) -> {
            DecisionHandle handle = new DecisionHandle();
            Thread settler = new Thread(() -> {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                handle.proceed();
            });
            settler.setDaemon(true);
            settler.start();
            return Decision.pending(handle);
        });
        bus.on(ProbeEvent.class).register(e -> handled.incrementAndGet());

        long start = System.currentTimeMillis();
        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(awaitUntil(() -> handled.get() == 1, 3_000), "待决提前放行后处理器应收到事件");
        assertEquals(0, bus.stats().pendingTimeouts());
        assertTrue(System.currentTimeMillis() - start < 1_500, "提前定论不应等满超时");
    }

    @Test
    void pendingTimeoutFailsOpenByDefault() throws Exception {
        bus.shutdown();
        bus = newBus(2, 100, 120);
        AtomicInteger handled = new AtomicInteger();
        bus.intercept(ProbeEvent.class).register((e, ctx) -> Decision.pending(new DecisionHandle()));
        bus.on(ProbeEvent.class).register(e -> handled.incrementAndGet());

        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(awaitUntil(() -> bus.stats().pendingTimeouts() == 1, 3_000), "待决超时应计数");
        assertTrue(awaitUntil(() -> handled.get() == 1, 1_000), "待决超时默认放行");
    }

    @Test
    void pendingTimeoutFailClosedBlocks() throws Exception {
        bus.shutdown();
        bus = newBus(2, 100, 120);
        AtomicInteger handled = new AtomicInteger();
        CountDownLatch settled = new CountDownLatch(1);
        bus.intercept(ProbeEvent.class).failClosed(true).register(new QQBotEventInterceptor<ProbeEvent>() {
            @Override
            public Decision preHandle(ProbeEvent event, EventContext ctx) {
                return Decision.pending(new DecisionHandle());
            }

            @Override
            public void after(ProbeEvent event, EventContext ctx) {
                settled.countDown();
            }
        });
        bus.on(ProbeEvent.class).register(e -> handled.incrementAndGet());

        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(settled.await(3, TimeUnit.SECONDS), "待决超时后应继续走 after");
        assertEquals(1, bus.stats().pendingTimeouts());
        assertEquals(0, handled.get(), "failClosed 的待决超时应拦下事件");
        assertEquals(1, bus.stats().blocked());
    }

    @Test
    void lateResolveAfterTimeoutIsIgnored() throws Exception {
        bus.shutdown();
        bus = newBus(2, 100, 120);
        AtomicInteger handled = new AtomicInteger();
        DecisionHandle handle = new DecisionHandle();
        bus.intercept(ProbeEvent.class).failClosed(true).register((e, ctx) -> Decision.pending(handle));
        bus.on(ProbeEvent.class).register(e -> handled.incrementAndGet());

        bus.dispatch(new ProbeEvent("g1"));

        assertTrue(awaitUntil(() -> bus.stats().blocked() == 1, 3_000), "超时应按 failClosed 拦下");
        assertTrue(handle.isSettled(), "超时即定论");
        handle.proceed();
        Thread.sleep(100);
        assertEquals(0, handled.get(), "迟到的放行不应撤销已定论的拦下");
    }

    // ---------------------------------------------------------------- 分区通道

    @Test
    void samePartitionKeyRunsSerializedInOrder() throws Exception {
        List<Long> order = new CopyOnWriteArrayList<>();
        AtomicInteger inFlight = new AtomicInteger();
        AtomicInteger maxInFlight = new AtomicInteger();
        bus.on(ProbeEvent.class).partitionKey(ProbeEvent::getKey).register(e -> {
            int now = inFlight.incrementAndGet();
            maxInFlight.accumulateAndGet(now, Math::max);
            try {
                Thread.sleep(20);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            order.add(e.getSeq());
            inFlight.decrementAndGet();
        });

        for (long i = 0; i < 6; i++) {
            ProbeEvent event = new ProbeEvent("same");
            event.setSeq(i);
            bus.dispatch(event);
        }

        assertTrue(awaitUntil(() -> order.size() == 6, 5_000), "同键事件未全部送达: " + order);
        assertEquals(1, maxInFlight.get(), "同一分区键必须串行");
        assertEquals(List.of(0L, 1L, 2L, 3L, 4L, 5L), order, "同键事件应按提交顺序执行");
    }

    @Test
    void differentPartitionKeysRunConcurrently() throws Exception {
        String[] keys = keysInDifferentLanes(2);
        CountDownLatch bothInside = new CountDownLatch(2);
        AtomicBoolean overlapped = new AtomicBoolean();
        bus.on(ProbeEvent.class).partitionKey(ProbeEvent::getKey).register(e -> {
            bothInside.countDown();
            try {
                overlapped.set(!bothInside.await(1, TimeUnit.SECONDS));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });

        bus.dispatch(new ProbeEvent(keys[0]));
        bus.dispatch(new ProbeEvent(keys[1]));

        assertTrue(awaitUntil(() -> bothInside.getCount() == 0, 3_000), "两个分区键应并行执行");
        assertFalse(overlapped.get(), "不同分区键不应互相等待");
    }

    /** 造两个哈希后落到不同通道的事件键，避免依赖散列运气。 */
    private static String[] keysInDifferentLanes(int laneCount) {
        List<String> candidates = List.of("k0", "k1", "k2", "k3", "k4", "k5", "k6", "k7");
        for (String a : candidates) {
            for (String b : candidates) {
                if (Math.floorMod(a.hashCode(), laneCount) != Math.floorMod(b.hashCode(), laneCount)) {
                    return new String[]{a, b};
                }
            }
        }
        throw new IllegalStateException("找不到落在不同通道的事件键");
    }

    // ---------------------------------------------------------------- 队列与停机

    @Test
    void queueFullDropsAndNeverBlocksCaller() throws Exception {
        bus.shutdown();
        // qqbot.event-queue-capacity 有 16 的下限，按下限压满队列
        bus = newBus(1, 16, 2_000);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch gate = new CountDownLatch(1);
        AtomicInteger handled = new AtomicInteger();
        bus.on(ProbeEvent.class).partitionKey(e -> "fixed").register(e -> {
            entered.countDown();
            try {
                gate.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            handled.incrementAndGet();
        });

        bus.dispatch(new ProbeEvent("slow"));
        assertTrue(entered.await(3, TimeUnit.SECONDS), "首条事件应开始执行");
        for (int i = 0; i < 16; i++) {
            bus.dispatch(new ProbeEvent("q" + i));
        }
        try {
            long start = System.currentTimeMillis();
            for (int i = 0; i < 20; i++) {
                bus.dispatch(new ProbeEvent("full" + i));
            }
            long cost = System.currentTimeMillis() - start;
            assertTrue(cost < 500, "队列满不得阻塞提交线程，实际耗时 " + cost + "ms");

            QQBotEventBus.Stats stats = bus.stats();
            assertEquals(20, stats.dropped(), "超出容量的事件应全部计入丢弃");
            assertEquals(16, stats.queued(), "在队事件应等于队列容量");
        } finally {
            gate.countDown();
        }
        assertTrue(awaitUntil(() -> handled.get() == 17, 5_000), "已入队事件应正常跑完");
    }

    @Test
    void shutdownDrainsQueuedEvents() throws Exception {
        bus.shutdown();
        bus = newBus(1, 100, 2_000);
        AtomicInteger handled = new AtomicInteger();
        bus.on(ProbeEvent.class).register(e -> {
            try {
                Thread.sleep(5);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            handled.incrementAndGet();
        });
        for (int i = 0; i < 20; i++) {
            bus.dispatch(new ProbeEvent("e" + i));
        }

        bus.shutdown();

        assertEquals(20, handled.get(), "停机前应把在队事件排空");
        assertEquals(0, bus.stats().dropped());
        assertEquals(0, bus.stats().queued());
    }

    @Test
    void dispatchAfterShutdownCountsAsDropped() {
        bus.shutdown();

        bus.dispatch(new ProbeEvent("late"));

        assertEquals(0, bus.stats().submitted());
        assertEquals(1, bus.stats().dropped());
    }

    @Test
    void shutdownDiscardsStalledQueueAndReportsIt() throws Exception {
        bus.shutdown();
        bus = newBus(1, 10, 2_000);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch gate = new CountDownLatch(1);
        bus.on(ProbeEvent.class).partitionKey(e -> "fixed").register(e -> {
            entered.countDown();
            try {
                gate.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });
        bus.dispatch(new ProbeEvent("stuck"));
        assertTrue(entered.await(3, TimeUnit.SECONDS));
        for (int i = 0; i < 5; i++) {
            bus.dispatch(new ProbeEvent("pending" + i));
        }

        long start = System.currentTimeMillis();
        bus.shutdown();
        long cost = System.currentTimeMillis() - start;
        QQBotEventBus.Stats stats = bus.stats();
        gate.countDown();

        assertEquals(5, stats.dropped(), "排空超时后残留在队事件应计入丢弃而不是静默消失");
        assertEquals(0, stats.queued());
        assertTrue(cost >= 2_500, "应给在队事件留出排空时间，实际等待 " + cost + "ms");
        assertTrue(cost < 10_000, "排空等待不应超过上限，实际等待 " + cost + "ms");
    }

    // ---------------------------------------------------------------- 入口异常兜底

    @Test
    void throwingPartitionKeyExtractorDoesNotEscapeCallerThread() {
        AtomicInteger handled = new AtomicInteger();
        bus.on(ProbeEvent.class).partitionKey(e -> {
            throw new IllegalStateException("分区键取不到");
        }).register(e -> handled.incrementAndGet());

        assertDoesNotThrow(() -> bus.dispatch(new ProbeEvent("bad")));

        assertEquals(1, bus.stats().dropped(), "分区键异常应计入丢弃");
        assertEquals(0, handled.get());
    }

    @Test
    void malformedEventBodyDroppedWithoutBreakingBus() throws Exception {
        AtomicInteger received = new AtomicInteger();
        bus.on(GuildCreateEvent.class).register(e -> received.incrementAndGet());

        Payload broken = new Payload();
        broken.setOp(0);
        broken.setId("EV-BAD");
        broken.setT("GUILD_CREATE");
        broken.setD(JsonUtil.tree("[1,2,3]"));
        assertDoesNotThrow(() -> bus.dispatch(broken));
        assertEquals(1, bus.stats().dropped(), "事件体结构不符应丢弃并计数");

        Payload good = new Payload();
        good.setOp(0);
        good.setId("EV-OK");
        good.setT("GUILD_CREATE");
        good.setD(JsonUtil.tree("{\"id\":\"G1\",\"name\":\"频道\"}"));
        bus.dispatch(good);

        assertTrue(awaitUntil(() -> received.get() == 1, 3_000), "坏事件之后总线仍应正常分发");
    }

    // ---------------------------------------------------------------- 多类型登记覆盖面

    @Test
    void parentTypeDeclarationStillCoversSiblingSubtypes() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        bus.on(GuildEvent.class, GuildCreateEvent.class).register(e -> hits.incrementAndGet());

        bus.dispatch(new GuildUpdateEvent());
        assertTrue(awaitUntil(() -> hits.get() == 1, 3_000), "声明父类型时应收到同级子类");

        bus.dispatch(new GuildCreateEvent());
        assertTrue(awaitUntil(() -> hits.get() == 2, 3_000), "子类型事件应命中同一条登记");
    }

    @Test
    void duplicateTypeDeclarationHitsRegistrationOnce() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        bus.on(GuildEvent.class, GuildEvent.class).register(e -> hits.incrementAndGet());

        bus.dispatch(new GuildCreateEvent());
        assertTrue(awaitUntil(() -> hits.get() == 1, 3_000));
        Thread.sleep(100);
        assertEquals(1, hits.get(), "一条事件对一次登记最多命中一次");
    }
}
