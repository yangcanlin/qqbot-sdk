package cn.meilinkj.qqbot.core.event;

import cn.meilinkj.qqbot.runtime.QQBot;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 单条事件的分发上下文（2.0+）：随事件在拦截链与处理器之间传递的临时笔记本。
 *
 * <p>用于跨插件传信息（如黑名单把命中原因写给日志插件）、记录拦截结果、
 * 以及在提前定论之后把剩余工作挪到善后线程池执行（{@link #runLater(Runnable)}）。
 * 上下文只属于当前这一条事件，不会带到下一条。</p>
 */
public final class EventContext {

    private final BotEvent event;
    private final Consumer<Runnable> deferredSink;
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();
    private final long startedAtNanos = System.nanoTime();

    private volatile String blockedBy;
    private volatile String blockReason;
    private volatile boolean deferredDiscarded;

    EventContext(BotEvent event, Consumer<Runnable> deferredSink) {
        this.event = Objects.requireNonNull(event, "event 不能为空");
        this.deferredSink = deferredSink;
    }

    /** 当前事件。 */
    public BotEvent event() {
        return event;
    }

    /** 当前机器人实例。 */
    public QQBot bot() {
        return event.bot();
    }

    /** 写入一个随本事件传递的属性；值为 null 等价于删除。 */
    public void put(String key, Object value) {
        Objects.requireNonNull(key, "key 不能为空");
        if (value == null) {
            attributes.remove(key);
        } else {
            attributes.put(key, value);
        }
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) attributes.get(key);
    }

    public Object remove(String key) {
        return attributes.remove(key);
    }

    /** 只读属性视图。 */
    public Map<String, Object> attributes() {
        return Map.copyOf(attributes);
    }

    /** 是否被某个拦截器拦下。 */
    public boolean isBlocked() {
        return blockedBy != null;
    }

    /** 拦下本事件的插件 id 或拦截器标识，未拦下为 null。 */
    public String blockedBy() {
        return blockedBy;
    }

    /** 拦截原因（由 {@code Decision.block(reason)} 或 failClosed 定论给出）。 */
    public String blockReason() {
        return blockReason;
    }

    /**
     * 把不挡分发路径的工作挪到善后线程池执行，例如提前放行后再回一句提示。
     *
     * <p>任务异常只记日志。善后队列已满或总线已关闭时任务被丢弃并计数，
     * 因此不要把"必须完成"的逻辑放在这里。</p>
     */
    public void runLater(Runnable task) {
        Objects.requireNonNull(task, "task 不能为空");
        if (deferredSink == null) {
            deferredDiscarded = true;
            return;
        }
        deferredSink.accept(task);
    }

    /** 本事件从进入总线到现在的耗时（毫秒）。 */
    public long elapsedMillis() {
        return (System.nanoTime() - startedAtNanos) / 1_000_000;
    }

    void markBlocked(String owner, String reason) {
        this.blockedBy = owner == null ? "unknown" : owner;
        this.blockReason = reason;
    }

    boolean isDeferredDiscarded() {
        return deferredDiscarded;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "EventContext[event=%s blockedBy=%s attrs=%d]",
                event.getEventType(), blockedBy, attributes.size());
    }
}
