package cn.meilinkj.qqbot.core.event;

import java.util.Objects;

/**
 * 拦截器对单条事件的处置结论（2.0+）。
 *
 * <ul>
 *   <li>{@link Kind#PROCEED}：放行，继续后面的拦截器与业务处理器；</li>
 *   <li>{@link Kind#BLOCK}：拦下，本事件不再交给任何业务处理器与原始监听；</li>
 *   <li>{@link Kind#PENDING}：待决，结论由 {@link DecisionHandle} 稍后给出，最长等待
 *       {@code qqbot.decision-timeout-ms}。</li>
 * </ul>
 */
public final class Decision {

    /** 结论类型。 */
    public enum Kind {
        PROCEED, BLOCK, PENDING
    }

    private static final Decision PROCEED = new Decision(Kind.PROCEED, null, null);

    private final Kind kind;
    private final String reason;
    private final DecisionHandle handle;

    private Decision(Kind kind, String reason, DecisionHandle handle) {
        this.kind = kind;
        this.reason = reason;
        this.handle = handle;
    }

    public static Decision proceed() {
        return PROCEED;
    }

    public static Decision block(String reason) {
        return new Decision(Kind.BLOCK, reason, null);
    }

    public static Decision block() {
        return new Decision(Kind.BLOCK, null, null);
    }

    /** 待决：结论稍后由手柄给出；手柄已定论时等同于该结论。 */
    public static Decision pending(DecisionHandle handle) {
        Objects.requireNonNull(handle, "handle 不能为空");
        return new Decision(Kind.PENDING, null, handle);
    }

    public Kind kind() {
        return kind;
    }

    public String reason() {
        return reason;
    }

    public DecisionHandle handle() {
        return handle;
    }

    public boolean isBlocked() {
        return kind == Kind.BLOCK;
    }

    public boolean isProceed() {
        return kind == Kind.PROCEED;
    }

    @Override
    public String toString() {
        return kind == Kind.BLOCK ? "BLOCK(" + reason + ")" : kind.name();
    }
}
