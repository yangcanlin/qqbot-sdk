package cn.meilinkj.qqbot.core.event;

import java.util.ArrayList;
import java.util.List;

/**
 * 事件类型集合工具：登记时去重，分发时判定命中。
 */
final class EventTargets {

    private EventTargets() {
    }

    /**
     * 去掉重复声明并保持登记顺序，其余原样保留。
     *
     * <p>这里<b>不</b>剔除父子重叠的类型：命中判定是布尔的（{@link #matches} 一条登记最多命中一次），
     * 剔除父类型只会让声明变成 {@code {GuildEvent, GuildCreateEvent}} 的登记收不到
     * {@code GuildUpdateEvent} 这类同级子类，把订阅范围悄悄缩小。</p>
     */
    static Class<?>[] normalize(Class<?>[] declared) {
        if (declared == null || declared.length == 0) {
            return new Class<?>[0];
        }
        List<Class<?>> kept = new ArrayList<>(declared.length);
        for (Class<?> candidate : declared) {
            if (candidate != null && !kept.contains(candidate)) {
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
