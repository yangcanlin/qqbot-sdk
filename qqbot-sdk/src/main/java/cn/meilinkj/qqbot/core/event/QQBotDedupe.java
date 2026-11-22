package cn.meilinkj.qqbot.core.event;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内置重复事件去重（2.0+，拦截链 0 号位，默认关闭）。
 *
 * <p>网关断线重连会用 session_id + seq 做 Resume 补发，同一条事件可能被投递两次；
 * 开启后重复事件在进入任何业务拦截器与处理器之前就被拦下，避免重复回复、重复计数。</p>
 *
 * <p>记录只在当前进程内有效（LRU + TTL，默认 4096 条 / 5 分钟，覆盖网关 Resume 补发的重复窗口；
 * 被动回复窗口本身群聊与单聊都是 60 分钟，两者不是一回事）。
 * 同一机器人部署多份进程要做跨进程去重时，请自行实现基于共享存储的拦截器，
 * 本类只解决单实例内的补发重复。</p>
 */
public final class QQBotDedupe implements QQBotEventInterceptor<BotEvent> {

    /** 固定排在拦截链最前。 */
    public static final int ORDER = Integer.MIN_VALUE;

    /** 命中重复时写入上下文的属性键。 */
    public static final String ATTRIBUTE_KEY = "qqbot.dedupe.key";

    private final Object mutex = new Object();
    private final Map<String, Long> seen;
    private final int maxEntries;
    private final long ttlMs;
    private final AtomicLong checked = new AtomicLong();
    private final AtomicLong duplicated = new AtomicLong();

    private volatile boolean enabled;

    public QQBotDedupe(boolean enabled, int maxEntries, long ttlMs) {
        this.enabled = enabled;
        this.maxEntries = Math.max(16, maxEntries);
        this.ttlMs = Math.max(1_000, ttlMs);
        this.seen = new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                return size() > QQBotDedupe.this.maxEntries;
            }
        };
    }

    @Override
    public Decision preHandle(BotEvent event, EventContext ctx) {
        if (!enabled) {
            return Decision.proceed();
        }
        String key = keyOf(event);
        if (key == null) {
            return Decision.proceed();
        }
        checked.incrementAndGet();
        long now = System.currentTimeMillis();
        boolean first;
        synchronized (mutex) {
            Long previous = seen.get(key);
            first = previous == null || now - previous > ttlMs;
            if (first) {
                seen.put(key, now);
            }
        }
        if (first) {
            return Decision.proceed();
        }
        duplicated.incrementAndGet();
        ctx.put(ATTRIBUTE_KEY, key);
        return Decision.block("重复事件（网关补发），去重键 " + key);
    }

    /** 去重键：优先 Payload 事件 id，其次事件名 + 事件体 id；都取不到返回 null（不去重）。 */
    public static String keyOf(BotEvent event) {
        if (event == null) {
            return null;
        }
        String id = event.getEventId();
        if (id != null && !id.isBlank()) {
            return id;
        }
        JsonNode raw = event.getRaw();
        if (raw != null) {
            JsonNode nodeId = raw.get("id");
            if (nodeId != null && nodeId.isTextual() && !nodeId.asText().isBlank()) {
                return event.getEventType() + ":" + nodeId.asText();
            }
        }
        return null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** 运行时开关；关闭时已存记录保留，重新打开后继续生效。 */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 参与判定的事件数。 */
    public long checked() {
        return checked.get();
    }

    /** 被判为重复并拦下的事件数。 */
    public long duplicated() {
        return duplicated.get();
    }

    /** 当前记录条数（诊断用）。 */
    public int size() {
        synchronized (mutex) {
            return seen.size();
        }
    }

    /** 清空记录。 */
    public void clear() {
        synchronized (mutex) {
            seen.clear();
        }
    }

    /** 诊断快照：按访问时间倒序给出最近的键，最多 50 条。 */
    public List<String> snapshotKeys() {
        synchronized (mutex) {
            List<String> keys = new ArrayList<>(seen.keySet());
            int from = Math.max(0, keys.size() - 50);
            return keys.subList(from, keys.size());
        }
    }
}
