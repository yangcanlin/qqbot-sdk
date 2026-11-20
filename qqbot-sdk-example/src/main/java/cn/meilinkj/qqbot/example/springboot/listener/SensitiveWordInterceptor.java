package cn.meilinkj.qqbot.example.springboot.listener;

import cn.meilinkj.qqbot.core.event.Decision;
import cn.meilinkj.qqbot.core.event.DecisionHandle;
import cn.meilinkj.qqbot.core.event.EventContext;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.spring.annotation.QQBotInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 注解式拦截器：返回 {@link Decision}，在全部处理器之前判定。
 *
 * <p>{@code failClosed = true} 表示"判不出来就当拦下"，黑名单/权限类规则建议开启；
 * 普通内容过滤保持默认 false，避免一条规则挂掉让机器人整体哑火。</p>
 *
 * <p>{@code @Order(10)} 让它在回声插件（{@code @Order(100)}）之前执行。</p>
 */
@Component
@Order(10)
public class SensitiveWordInterceptor {

    private static final Set<String> BLOCKED_WORDS = Set.of("屏蔽", "广告");

    private static final Logger log = LoggerFactory.getLogger(SensitiveWordInterceptor.class);

    private final ExecutorService remoteCheckPool = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "remote-blacklist-check");
        thread.setDaemon(true);
        return thread;
    });

    /** 同步定论：内容命中敏感词直接拦下，后面的处理器与原始监听都收不到。 */
    @QQBotInterceptor(value = GroupAtMessageCreateEvent.class, failClosed = true)
    public Decision blockSensitiveContent(GroupAtMessageCreateEvent event, EventContext ctx) {
        String content = event.getContent();
        for (String word : BLOCKED_WORDS) {
            if (content != null && content.contains(word)) {
                return Decision.block("内容含敏感词：" + word);
            }
        }
        ctx.put("audit.reason", "内容放行");
        return Decision.proceed();
    }

    /**
     * 待决定论：结论来自其它线程（远端风控、人工确认）。
     * 待决期间当前会话通道被占用，最长等 {@code qqbot.shared.decision-timeout-ms}（默认 2000ms），
     * 超时后按本拦截器的 failClosed 取指定论——所以远端一定要设置自己的超时。
     */
    @QQBotInterceptor(value = GroupAtMessageCreateEvent.class, byConversation = true)
    public Decision pendingRemoteCheck(GroupAtMessageCreateEvent event, EventContext ctx) {
        DecisionHandle handle = new DecisionHandle();
        remoteCheckPool.execute(() -> {
            boolean allowed = event.getContent() == null || !event.getContent().contains("禁止");
            if (allowed) {
                handle.proceed();
            } else {
                handle.block("远端风控命中");
            }
        });
        return Decision.pending(handle);
    }
}
