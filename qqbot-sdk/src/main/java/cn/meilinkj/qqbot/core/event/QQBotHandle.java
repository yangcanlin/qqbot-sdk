package cn.meilinkj.qqbot.core.event;

import java.util.Locale;
import java.util.Objects;

/**
 * 订阅登记回执（2.0+）：一次 {@code on}/{@code intercept}/{@code onRaw} 得到一条句柄，
 * 用于开关、诊断与撤销。
 *
 * <p>插件作用域内的句柄会随作用域关闭一起撤销，不需要业务代码自己保存；
 * 只在运行时临时登记、又需要精确回收时才使用 {@link #close()}。</p>
 */
public final class QQBotHandle {

    private final QQBotEventBus bus;
    private final Subscription<? extends BotEvent> subscription;

    QQBotHandle(QQBotEventBus bus, Subscription<? extends BotEvent> subscription) {
        this.bus = Objects.requireNonNull(bus, "bus 不能为空");
        this.subscription = Objects.requireNonNull(subscription, "subscription 不能为空");
    }

    /** 登记 id。 */
    public String id() {
        return subscription.id();
    }

    /** 归属插件 id；总线直接登记时为 {@code global}。 */
    public String owner() {
        return subscription.owner();
    }

    /** 执行顺序，数字小的先执行。 */
    public int order() {
        return subscription.order();
    }

    /** 订阅的事件类型（登记顺序保留，重复类型已去重）。 */
    public String eventTypes() {
        return subscription.describeTargets();
    }

    /** 是否处于启用状态。 */
    public boolean isEnabled() {
        return subscription.enabled;
    }

    /**
     * 临时开关本条登记：关闭后本条不再收事件，但登记仍在，可随时再打开。
     * 与 {@link #close()} 的区别是 close 会彻底撤销。
     */
    public void setEnabled(boolean enabled) {
        if (!subscription.registered) {
            throw new IllegalStateException("登记已撤销，无法再修改开关: " + this);
        }
        subscription.enabled = enabled;
    }

    /** 是否仍在总线中。 */
    public boolean isRegistered() {
        return subscription.registered;
    }

    /** 撤销本条登记。重复调用无副作用。 */
    public void close() {
        bus.unsubscribe(subscription);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "QQBotHandle[id=%s owner=%s order=%d events=%s enabled=%s registered=%s]",
                subscription.id(), subscription.owner(), subscription.order(), eventTypes(),
                subscription.enabled, subscription.registered);
    }
}
