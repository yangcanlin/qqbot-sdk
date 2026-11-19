package cn.meilinkj.qqbot.core.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * 内置分区键：让"同一会话"的事件排到同一个分区通道里严格串行。
 *
 * <p>群聊取 {@code groupOpenid}、频道取 {@code guildId}、子频道取 {@code channelId}，
 * 都没有时退化为事件 id（等价于不做串行约束）。只读公开 getter，不依赖具体事件子类，
 * 新增事件类型无需改这里。</p>
 */
public final class PartitionKeys {

    private static final Logger log = LoggerFactory.getLogger(PartitionKeys.class);

    /** 按会话串行：同一群/同一频道的事件先进同一通道，前后顺序可信。 */
    public static final Function<BotEvent, Object> CONVERSATION = PartitionKeys::conversation;

    private static final String[] CANDIDATE_GETTERS = {"getGroupOpenid", "getGuildId", "getChannelId"};

    private static final Map<Class<?>, MethodHandle[]> CACHE = new ConcurrentHashMap<>();

    private PartitionKeys() {
    }

    /** 返回该事件的会话键；无法判定时用事件 id 兜底。 */
    public static Object conversation(BotEvent event) {
        if (event == null) {
            return null;
        }
        for (MethodHandle handle : handlesFor(event.getClass())) {
            if (handle == null) {
                continue;
            }
            try {
                Object value = handle.invoke(event);
                if (value != null) {
                    return value;
                }
            } catch (Throwable e) {
                log.debug("分区键取值失败 event={} getter={}", event.getEventType(), handle, e);
            }
        }
        return event.getEventId();
    }

    private static MethodHandle[] handlesFor(Class<?> type) {
        return CACHE.computeIfAbsent(type, PartitionKeys::resolve);
    }

    private static MethodHandle[] resolve(Class<?> type) {
        MethodHandle[] handles = new MethodHandle[CANDIDATE_GETTERS.length];
        for (int i = 0; i < CANDIDATE_GETTERS.length; i++) {
            handles[i] = lookup(type, CANDIDATE_GETTERS[i]);
        }
        return handles;
    }

    private static MethodHandle lookup(Class<?> type, String name) {
        try {
            Method method = type.getMethod(name);
            if (method.getParameterCount() != 0 || method.getReturnType() == void.class) {
                return null;
            }
            return MethodHandles.lookup().unreflect(method);
        } catch (NoSuchMethodException e) {
            return null;
        } catch (Exception e) {
            log.debug("分区键 getter 解析失败 {}: {}", type.getName(), e.getMessage());
            return null;
        }
    }
}
