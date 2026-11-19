package cn.meilinkj.qqbot.core.event;

import java.util.ArrayList;
import java.util.List;

/**
 * 事件类型集合工具：把"父子重叠"的类型清单压成最小互不包含集合，并做命中判定。
 */
final class EventTargets {

    private EventTargets() {
    }

    /**
     * 剔除能被同集合中其他类型赋值的父类型，保证一条事件对一次登记最多命中一次。
     * 例：{@code {GuildEvent, GuildCreateEvent}} → {@code {GuildCreateEvent}}；
     * {@code {GuildCreateEvent, GuildUpdateEvent}} 原样保留。
     */
    static Class<?>[] minimize(Class<?>[] declared) {
        if (declared == null || declared.length <= 1) {
            return declared == null ? new Class<?>[0] : declared;
        }
        List<Class<?>> kept = new ArrayList<>(declared.length);
        for (Class<?> candidate : declared) {
            boolean covered = false;
            for (Class<?> other : declared) {
                if (other != candidate && candidate.isAssignableFrom(other)) {
                    covered = true;
                    break;
                }
            }
            if (!covered) {
                kept.add(candidate);
            }
        }
        return kept.toArray(new Class<?>[0]);
    }

    static boolean matches(Class<?>[] targets, BotEvent event) {
        for (Class<?> target : targets) {
            if (target.isInstance(event)) {
                return true;
            }
        }
        return false;
    }

    static String describe(Class<?>[] targets) {
        StringBuilder sb = new StringBuilder();
        for (Class<?> target : targets) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(target.getSimpleName());
        }
        return sb.toString();
    }
}
