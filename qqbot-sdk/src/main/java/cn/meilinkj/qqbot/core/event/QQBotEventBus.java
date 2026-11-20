package cn.meilinkj.qqbot.core.event;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.gateway.Payload;
import cn.meilinkj.qqbot.runtime.QQBot;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 事件总线（2.0+，取代 1.x 的 {@code EventDispatcher}）：一台机器人一条总线。
 *
 * <p>分发顺序：去重（0 号拦截器，默认关）→ 拦截器链 → 处理器 → 原始监听。
 * 拦截器给出 {@code BLOCK} 后，处理器与原始监听都不会收到本事件。</p>
 *
 * <p>并发模型：N 个分区通道（{@code qqbot.event-threads}，默认 4），每条事件按分区键
 * 落到一个通道。未声明分区键时轮转分派（并行、跨事件不保证顺序）；声明后同键严格串行，
 * 待决判定会占住该通道直到出结论或超时。通道队列有上限（{@code qqbot.event-queue-capacity}），
 * 满了丢弃新事件并计数告警，绝不阻塞网关读线程。</p>
 *
 * <p>异常隔离：单个处理器或拦截器抛出的任何异常（含 {@code Error}）只影响自己，
 * 同事件的其他处理器继续执行；拦截器异常默认放行，可用 {@code failClosed(true)} 改为拦下。
 * 事件构造与分区键提取发生在网关读线程上，这里的异常一律计入丢弃并限频告警，
 * 不会沿读线程上抛拖垮连接。</p>
 *
 * <p>停机：{@link #shutdown()} 先关闸不再接收新事件，再等在队事件跑完；
 * 超时仍未执行的计入丢弃并告警，不会静默消失。</p>
 */
public final class QQBotEventBus implements AutoCloseable {

    /** 总线直接登记时的归属标识。 */
    public static final String GLOBAL_OWNER = "global";

    private static final Logger log = LoggerFactory.getLogger(QQBotEventBus.class);
    private static final long DROP_WARN_INTERVAL_MS = 30_000;
    /** 停机后等在队事件跑完的最长时间，超时部分计入丢弃并告警。 */
    private static final long SHUTDOWN_DRAIN_TIMEOUT_MS = 3_000;

    private final List<InterceptorSubscription<? extends BotEvent>> interceptors = new CopyOnWriteArrayList<>();
    private final List<Subscription<? extends BotEvent>> handlers = new CopyOnWriteArrayList<>();
    private final Lane[] lanes;
    private final Lane deferredLane;
    private final QQBotDedupe dedupe;
    private final long decisionTimeoutMs;
    private final AtomicLong idSeq = new AtomicLong();
    private final AtomicLong roundRobin = new AtomicLong();
    /** 登记与撤销在这把锁上串行，保证按 order 插入的位置稳定；分发不加锁。 */
    private final Object registrationLock = new Object();
    /** 分发入口异常（事件构造、分区键提取）告警限频，避免平台字段变更时刷屏。 */
    private final AtomicLong lastDispatchWarnAt = new AtomicLong();

    private final AtomicLong submitted = new AtomicLong();
    private final AtomicLong blocked = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong passiveDropped = new AtomicLong();
    private final AtomicLong pendingTimeouts = new AtomicLong();
    private final AtomicLong deferredDropped = new AtomicLong();

    private volatile QQBot bot;
    private volatile boolean passive;
    private volatile boolean running = true;

    public QQBotEventBus(QQBotConfig config) {
        this(config, config.getAppId());
    }

    public QQBotEventBus(QQBotConfig config, String name) {
        int laneCount = Math.max(1, config.getEventThreads());
        int capacity = config.getEventQueueCapacity();
        this.decisionTimeoutMs = config.getDecisionTimeoutMs();
        this.lanes = new Lane[laneCount];
        for (int i = 0; i < laneCount; i++) {
            lanes[i] = new Lane(String.format(Locale.ROOT, "qqbot-event-%s-%d", name, i),
                    capacity, dropped);
        }
        this.deferredLane = new Lane(String.format(Locale.ROOT, "qqbot-deferred-%s", name),
                capacity, deferredDropped);
        this.dedupe = new QQBotDedupe(config.isDedupeEnabled(), config.getDedupeMaxEntries(), config.getDedupeTtlMs());
        registerInterceptor(new InterceptorSubscription<>(nextId("D"), "dedupe", QQBotDedupe.ORDER,
                new Class<?>[]{BotEvent.class}, null, dedupe, false));
    }

    // ---------------------------------------------------------------- 登记

    /** 按事件类型登记处理器，后续用 {@code order}/{@code partitionKey} 调整。 */
    public <E extends BotEvent> QQBotListenerBuilder<E> on(Class<E> type) {
        return new QQBotListenerBuilder<>(this, GLOBAL_OWNER, new Class<?>[]{type}, 0);
    }

    /** 一条登记订阅多个事件类型（重复类型自动去重；一条事件对一次登记最多命中一次）。 */
    @SafeVarargs
    public final QQBotListenerBuilder<BotEvent> on(Class<? extends BotEvent>... types) {
        return new QQBotListenerBuilder<>(this, GLOBAL_OWNER, types, 0);
    }

    /** 登记拦截器：在全部处理器之前执行。 */
    public <E extends BotEvent> QQBotInterceptorBuilder<E> intercept(Class<E> type) {
        return new QQBotInterceptorBuilder<>(this, GLOBAL_OWNER, new Class<?>[]{type}, 0);
    }

    @SafeVarargs
    public final QQBotInterceptorBuilder<BotEvent> intercept(Class<? extends BotEvent>... types) {
        return new QQBotInterceptorBuilder<>(this, GLOBAL_OWNER, types, 0);
    }

    /** 按官方事件名登记原始监听。 */
    public QQBotHandle onRaw(String eventName, Consumer<JsonNode> consumer) {
        return onRaw(eventName, GLOBAL_OWNER, consumer);
    }

    /** 按官方事件名登记原始监听并指定顺序。 */
    public QQBotHandle onRaw(String eventName, int order, Consumer<JsonNode> consumer) {
        return onRaw(eventName, GLOBAL_OWNER, order, consumer);
    }

    QQBotHandle onRaw(String eventName, String owner, Consumer<JsonNode> consumer) {
        return onRaw(eventName, owner, RawSubscription.DEFAULT_ORDER, consumer);
    }

    QQBotHandle onRaw(String eventName, String owner, int order, Consumer<JsonNode> consumer) {
        return registerHandler(new RawSubscription(nextId("R"), owner, order, eventName, consumer));
    }

    /** 开一个插件作用域：登记项归属该插件，可整体撤销。 */
    public QQBotScope scope(String pluginId) {
        return scope(pluginId, 0);
    }

    /**
     * 开一个带默认顺序的插件作用域：作用域内未显式指定 {@code order} 的登记
     * 继承 {@code defaultOrder}（插件的 {@code order()} 即由此进入拦截链与处理器链）。
     */
    public QQBotScope scope(String pluginId, int defaultOrder) {
        return new QQBotScope(this, pluginId, defaultOrder);
    }

    // ---------------------------------------------------------------- 诊断

    /** 全部登记（拦截器在前，各自按顺序排列）。 */
    public List<QQBotHandle> handles() {
        List<QQBotHandle> all = new ArrayList<>();
        for (InterceptorSubscription<? extends BotEvent> s : interceptors) {
            if (s.registered) {
                all.add(new QQBotHandle(this, s));
            }
        }
        for (Subscription<? extends BotEvent> s : handlers) {
            if (s.registered) {
                all.add(new QQBotHandle(this, s));
            }
        }
        return all;
    }

    /** 指定归属插件的登记。 */
    public List<QQBotHandle> handles(String owner) {
        List<QQBotHandle> matched = new ArrayList<>();
        for (QQBotHandle handle : handles()) {
            if (handle.owner().equals(owner)) {
                matched.add(handle);
            }
        }
        return matched;
    }

    /** 分发与队列计数快照。 */
    public Stats stats() {
        return new Stats(submitted.get(), blocked.get(), dropped.get(), passiveDropped.get(),
                pendingTimeouts.get(), deferredDropped.get(), queuedTasks());
    }

    /** 全部通道（含善后通道）当前在队任务数（不含正在执行的那条）。 */
    private int queuedTasks() {
        int queued = deferredLane.size();
        for (Lane lane : lanes) {
            queued += lane.size();
        }
        return queued;
    }

    /** 停机排空用：在队任务 + 各通道正在执行的任务。 */
    private int pendingTasks() {
        int pending = deferredLane.pending();
        for (Lane lane : lanes) {
            pending += lane.pending();
        }
        return pending;
    }

    /** 多行文本快照，启动日志与排查用。 */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append("事件总线 ").append(bot == null ? "(未绑定实例)" : bot.name())
                .append("：通道 ").append(lanes.length).append(" 个，队列容量 ")
                .append(lanes[0].capacity).append("，待决超时 ").append(decisionTimeoutMs).append("ms")
                .append("，去重 ").append(dedupe.isEnabled() ? "开" : "关").append('\n');
        for (QQBotHandle handle : handles()) {
            sb.append("  ").append(handle).append('\n');
        }
        sb.append("  ").append(stats());
        return sb.toString();
    }

    // ---------------------------------------------------------------- 内部登记入口

    QQBotHandle registerListener(ListenerSubscription<? extends BotEvent> subscription) {
        return registerHandler(subscription);
    }

    QQBotHandle registerHandler(Subscription<? extends BotEvent> subscription) {
        synchronized (registrationLock) {
            insertSorted(handlers, subscription);
        }
        log.debug("登记处理器 {}", subscription.id());
        return new QQBotHandle(this, subscription);
    }

    QQBotHandle registerInterceptor(InterceptorSubscription<? extends BotEvent> subscription) {
        synchronized (registrationLock) {
            insertSorted(interceptors, subscription);
        }
        log.debug("登记拦截器 {}", subscription.id());
        return new QQBotHandle(this, subscription);
    }

    void unsubscribe(Subscription<? extends BotEvent> subscription) {
        if (subscription == null || !subscription.registered) {
            return;
        }
        subscription.registered = false;
        synchronized (registrationLock) {
            interceptors.remove(subscription);
            handlers.remove(subscription);
        }
    }

    /** 撤销某个插件的全部登记（拦截器与处理器一起走）。 */
    void unsubscribeAll(String owner) {
        synchronized (registrationLock) {
            interceptors.stream().filter(s -> s.owner().equals(owner)).forEach(this::unsubscribe);
            handlers.stream().filter(s -> s.owner().equals(owner)).forEach(this::unsubscribe);
        }
    }

    String nextId(String kind) {
        return kind + idSeq.incrementAndGet();
    }

    private static <T extends Subscription<?>> void insertSorted(List<T> list, T entry) {
        int index = list.size();
        while (index > 0 && list.get(index - 1).order() > entry.order()) {
            index--;
        }
        if (index == list.size()) {
            list.add(entry);
        } else {
            list.add(index, entry);
        }
    }

    // ---------------------------------------------------------------- 分发

    /** 绑定实例（由 {@link QQBot} 构造时调用），事件用它标识来源机器人。 */
    public void bindBot(QQBot bot) {
        this.bot = bot;
    }

    /** 本总线归属的机器人实例；未绑定时为 null。 */
    public QQBot bot() {
        return bot;
    }

    /** 内置去重拦截器。 */
    public QQBotDedupe dedupe() {
        return dedupe;
    }

    /** 备机模式：只丢业务事件，网关生命周期不受影响。 */
    public boolean isPassive() {
        return passive;
    }

    public void setPassive(boolean passive) {
        if (this.passive != passive) {
            this.passive = passive;
            log.info("事件总线 {}：被动模式={}（备机不派发消息，生命周期回调照常）",
                    bot == null ? "global" : bot.name(), passive);
        }
    }

    /** 分发网关 Dispatch（op=0）事件。本方法在网关读线程上执行，任何异常都必须在这里止住。 */
    public void dispatch(Payload payload) {
        String name = payload.getT();
        BotEvent event;
        try {
            EventType type = EventType.fromName(name);
            event = type != null ? type.create(payload.getD()) : generic(name);
        } catch (Throwable t) {
            dropped.incrementAndGet();
            warnDispatchFailure("事件构造失败", name, t);
            return;
        }
        event.setEventId(payload.getId());
        event.setSeq(payload.getS());
        event.setEventType(name);
        event.setRaw(payload.getD());
        event.setBot(bot);
        dispatch(event);
    }

    private static GenericEvent generic(String name) {
        log.debug("未建模事件 {}，以 GenericEvent 分发", name);
        return new GenericEvent();
    }

    /** 直接分发一个已构造好的事件（测试与自建事件用）。 */
    public void dispatch(BotEvent event) {
        if (event == null) {
            return;
        }
        if (!running) {
            dropped.incrementAndGet();
            return;
        }
        if (event.bot() == null) {
            event.setBot(bot);
        }
        submitted.incrementAndGet();
        if (passive) {
            passiveDropped.incrementAndGet();
            log.debug("备机丢弃事件 {}", event.getEventType());
            return;
        }
        int lane;
        try {
            lane = laneFor(event);
        } catch (Throwable t) {
            dropped.incrementAndGet();
            warnDispatchFailure("分区键提取失败", event.getEventType(), t);
            return;
        }
        lanes[lane].submit(() -> runChain(event));
    }

    private void warnDispatchFailure(String what, String eventName, Throwable cause) {
        long now = System.currentTimeMillis();
        long last = lastDispatchWarnAt.get();
        if (now - last >= DROP_WARN_INTERVAL_MS && lastDispatchWarnAt.compareAndSet(last, now)) {
            log.error("{}，事件已丢弃 event={}（{} 秒内同类异常只报一次）", what, eventName,
                    DROP_WARN_INTERVAL_MS / 1000, cause);
        }
    }

    private int laneFor(BotEvent event) {
        Function<Object, ?> extractor = firstPartitionKey(event);
        if (extractor != null) {
            Object key = extractor.apply(event);
            if (key != null) {
                return Math.floorMod(key.hashCode(), lanes.length);
            }
        }
        return Math.floorMod(roundRobin.getAndIncrement(), lanes.length);
    }

    /** 取匹配本事件、且声明了分区键的第一条登记（按顺序），决定本事件落到哪个通道。 */
    @SuppressWarnings("unchecked")
    private Function<Object, ?> firstPartitionKey(BotEvent event) {
        for (InterceptorSubscription<? extends BotEvent> s : interceptors) {
            if (s.registered && s.enabled && s.partitionKey() != null && s.matches(event)) {
                return (Function<Object, ?>) (Function<?, ?>) s.partitionKey();
            }
        }
        for (Subscription<? extends BotEvent> s : handlers) {
            if (s.registered && s.enabled && s.partitionKey() != null && s.matches(event)) {
                return (Function<Object, ?>) (Function<?, ?>) s.partitionKey();
            }
        }
        return null;
    }

    /** 事件处理线程入口：拦截链 → 处理器 → 原始监听，倒序执行 after 钩子。 */
    private void runChain(BotEvent event) {
        EventContext ctx = new EventContext(event, deferredLane::submit);
        List<InterceptorSubscription<? extends BotEvent>> executed = new ArrayList<>();
        try {
            for (InterceptorSubscription<? extends BotEvent> s : List.copyOf(interceptors)) {
                if (!s.registered || !s.enabled || !s.matches(event)) {
                    continue;
                }
                executed.add(s);
                Decision decision = decide(s, event, ctx);
                if (decision.isBlocked()) {
                    ctx.markBlocked(s.owner(), decision.reason());
                    blocked.incrementAndGet();
                    log.debug("事件被拦下 event={} owner={} reason={}", event.getEventType(), s.owner(), decision.reason());
                    return;
                }
            }
            for (Subscription<? extends BotEvent> s : List.copyOf(handlers)) {
                if (!s.registered || !s.enabled || !s.matches(event)) {
                    continue;
                }
                try {
                    ((Handler) s).invoke(event, ctx);
                } catch (Throwable t) {
                    log.error("事件处理器执行异常 event={} owner={} id={}", event.getEventType(), s.owner(), s.id(), t);
                }
            }
        } catch (Throwable t) {
            log.error("事件分发异常 event={}", event.getEventType(), t);
        } finally {
            for (int i = executed.size() - 1; i >= 0; i--) {
                InterceptorSubscription<? extends BotEvent> s = executed.get(i);
                try {
                    s.after(event, ctx);
                } catch (Throwable t) {
                    log.error("拦截器 after 钩子异常 event={} owner={} id={}",
                            event.getEventType(), s.owner(), s.id(), t);
                }
            }
        }
    }

    private Decision decide(InterceptorSubscription<? extends BotEvent> s, BotEvent event, EventContext ctx) {
        Decision decision;
        try {
            decision = s.preHandle(event, ctx);
        } catch (Throwable t) {
            log.error("拦截器执行异常 event={} owner={} id={}，取向={}", event.getEventType(),
                    s.owner(), s.id(), s.failClosed() ? "拦下" : "放行", t);
            return s.failClosed() ? Decision.block("拦截器异常（failClosed）") : Decision.proceed();
        }
        if (decision == null) {
            return Decision.proceed();
        }
        if (decision.kind() == Decision.Kind.PENDING) {
            Decision fallback = s.failClosed()
                    ? Decision.block("待决判定超时（failClosed）")
                    : Decision.proceed();
            DecisionHandle.Outcome outcome = decision.handle().resolve(decisionTimeoutMs, fallback);
            if (outcome.timedOut()) {
                pendingTimeouts.incrementAndGet();
                log.warn("待决判定超时 event={} owner={} 等待={}ms 取向={}（期间该分区通道被占用）",
                        event.getEventType(), s.owner(), decisionTimeoutMs,
                        s.failClosed() ? "拦下" : "放行");
            }
            return outcome.decision();
        }
        return decision;
    }

    /** 停止接收新事件，等在队事件跑完；超过 {@value #SHUTDOWN_DRAIN_TIMEOUT_MS} 毫秒没跑完的计入丢弃。 */
    public void shutdown() {
        if (!running) {
            return;
        }
        running = false;
        for (Lane lane : lanes) {
            lane.stop();
        }
        deferredLane.stop();
        long deadline = System.currentTimeMillis() + SHUTDOWN_DRAIN_TIMEOUT_MS;
        while (pendingTasks() > 0 && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        int abandoned = 0;
        for (Lane lane : lanes) {
            abandoned += lane.discardPending();
        }
        abandoned += deferredLane.discardPending();
        if (abandoned > 0) {
            long total = dropped.addAndGet(abandoned);
            log.error("停机排空超时，丢弃在队事件 {} 条（累计丢弃 {} 条），请调大 qqbot.event-threads 或缩短慢处理器",
                    abandoned, total);
        }
    }

    @Override
    public void close() {
        shutdown();
    }

    /** 分发与队列计数。 */
    public record Stats(long submitted, long blocked, long dropped, long passiveDropped,
                        long pendingTimeouts, long deferredDropped, int queued) {

        @Override
        public String toString() {
            return String.format(Locale.ROOT,
                    "Stats[已提交=%d 拦下=%d 队列满丢弃=%d 备机丢弃=%d 待决超时=%d 善后丢弃=%d 在队=%d]",
                    submitted, blocked, dropped, passiveDropped, pendingTimeouts, deferredDropped, queued);
        }
    }

    /** 单个分区通道：一条守护线程 + 有界队列，队列满丢弃并限频告警。 */
    private static final class Lane {

        private final String name;
        private final int capacity;
        private final Deque<Runnable> queue = new ArrayDeque<>();
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition notEmpty = lock.newCondition();
        private final Thread worker;
        private final AtomicLong droppedCounter;
        /** 每条通道各自限频，避免一个通道刷屏压制其他通道。 */
        private final AtomicLong lastDropWarnAt = new AtomicLong();
        /** 已从队列取出、正在执行的任务数：停机排空要等它归零，否则最后一条事件会被漏等。 */
        private final AtomicInteger inFlight = new AtomicInteger();

        private volatile boolean running = true;

        Lane(String name, int capacity, AtomicLong droppedCounter) {
            this.name = name;
            this.capacity = Math.max(1, capacity);
            this.droppedCounter = droppedCounter;
            this.worker = new Thread(this::loop, name);
            this.worker.setDaemon(true);
            this.worker.start();
        }

        void submit(Runnable task) {
            boolean full;
            lock.lock();
            try {
                full = !running || queue.size() >= capacity;
                if (!full) {
                    queue.addLast(task);
                    notEmpty.signal();
                }
            } finally {
                lock.unlock();
            }
            if (full) {
                long total = droppedCounter.incrementAndGet();
                long now = System.currentTimeMillis();
                long last = lastDropWarnAt.get();
                if (now - last >= DROP_WARN_INTERVAL_MS && lastDropWarnAt.compareAndSet(last, now)) {
                    log.error("事件队列已满（{}，单通道容量 {}），累计丢弃 {} 条事件；"
                                    + "请检查慢处理器/插件，或调大 qqbot.event-threads 与 qqbot.event-queue-capacity",
                            name, capacity, total);
                }
            }
        }

        int size() {
            lock.lock();
            try {
                return queue.size();
            } finally {
                lock.unlock();
            }
        }

        /** 排空判定用：在队任务 + 本通道正在执行的任务。 */
        int pending() {
            return size() + inFlight.get();
        }

        /** 停机后仍留在队列里的事件：取走并返回条数，由调用方计入丢弃，绝不静默消失。 */
        int discardPending() {
            lock.lock();
            try {
                int pending = queue.size();
                queue.clear();
                return pending;
            } finally {
                lock.unlock();
            }
        }

        private void loop() {
            while (true) {
                Runnable task;
                lock.lock();
                try {
                    while (queue.isEmpty()) {
                        if (!running) {
                            return;
                        }
                        try {
                            notEmpty.await();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            discardRemaining();
                            return;
                        }
                    }
                    task = queue.pollFirst();
                    if (task != null) {
                        inFlight.incrementAndGet();
                    }
                } finally {
                    lock.unlock();
                }
                try {
                    task.run();
                } catch (Throwable t) {
                    log.error("事件任务执行异常 lane={}", name, t);
                } finally {
                    inFlight.decrementAndGet();
                }
            }
        }

        /** 本线程被中断时退出：把没跑的事件计入丢弃，避免停机时静默丢消息。 */
        private void discardRemaining() {
            int pending = queue.size();
            queue.clear();
            if (pending > 0) {
                long total = droppedCounter.addAndGet(pending);
                log.error("通道 {} 被中断，未执行的 {} 条事件计入丢弃（累计 {} 条）", name, pending, total);
            }
        }

        void stop() {
            running = false;
            lock.lock();
            try {
                notEmpty.signalAll();
            } finally {
                lock.unlock();
            }
        }
    }
}
