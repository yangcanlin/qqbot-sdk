package cn.meilinkj.qqbot.core.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 拦截决策手柄（2.0+）：让拦截器在方法返回之前就定论，或交给外部线程定论。
 *
 * <p>三种用法：</p>
 * <pre>{@code
 * // 1. 提前定论：判完立刻放行，方法体剩下的工作不挡分发
 * handle.proceed();
 * ctx.runLater(() -> slowWork());
 * return Decision.pending(handle);
 *
 * // 2. 待决判定：结论来自回调线程（远程黑名单服务、人工确认）
 * remoteService.check(event, (blocked, reason) -> blocked ? handle.block(reason) : handle.proceed());
 * return Decision.pending(handle);
 *
 * // 3. 同步定论：不需要手柄，直接 return Decision.proceed() / Decision.block(...)
 * }</pre>
 *
 * <p>第一次定论生效；重复定论与超时之后的迟到定论都会被忽略并记 debug 日志。
 * 待决期间当前事件分区通道会被占用到 {@code qqbot.decision-timeout-ms}（默认 2000ms）为止，
 * 超时后按拦截器的 failClosed 声明定论。</p>
 */
public final class DecisionHandle {

    private static final Logger log = LoggerFactory.getLogger(DecisionHandle.class);

    private final CompletableFuture<Decision> future = new CompletableFuture<>();

    /** 立即放行本事件给后续拦截器与处理器。 */
    public void proceed() {
        settle(Decision.proceed());
    }

    /** 立即拦下本事件：后续拦截器、业务处理器与原始监听都不再收到。 */
    public void block() {
        block(null);
    }

    /** 立即拦下本事件并给出原因，写入 {@link EventContext} 供日志与诊断。 */
    public void block(String reason) {
        settle(Decision.block(reason));
    }

    /** 是否已经定论（含超时定论）。 */
    public boolean isSettled() {
        return future.isDone();
    }

    private void settle(Decision decision) {
        Decision effective = decision;
        if (decision.kind() == Decision.Kind.PENDING) {
            log.warn("决策手柄不能以待决定论，按放行处理");
            effective = Decision.proceed();
        }
        if (!future.complete(effective)) {
            log.debug("决策手柄重复定论被忽略：{}", effective);
        }
    }

    /**
     * 等待定论结果。超时用 {@code timeoutFallback} 定论并标记 {@code timedOut}；
     * 中断按超时处理并恢复中断标记。
     */
    Outcome resolve(long timeoutMs, Decision timeoutFallback) {
        if (future.isDone()) {
            return new Outcome(future.getNow(timeoutFallback), false);
        }
        try {
            return new Outcome(future.get(timeoutMs, TimeUnit.MILLISECONDS), false);
        } catch (TimeoutException e) {
            boolean won = future.complete(timeoutFallback);
            return new Outcome(future.getNow(timeoutFallback), won);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            boolean won = future.complete(timeoutFallback);
            return new Outcome(future.getNow(timeoutFallback), won);
        } catch (ExecutionException e) {
            return new Outcome(timeoutFallback, true);
        }
    }

    /** 待决等待结果：结论与是否超时。 */
    record Outcome(Decision decision, boolean timedOut) {
    }
}
