package cn.meilinkj.qqbot.example.springboot.listener;

import cn.meilinkj.qqbot.core.event.EventContext;
import cn.meilinkj.qqbot.core.event.QQBotEventHandler;
import cn.meilinkj.qqbot.core.event.message.GroupMessageCreateEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 接口式订阅（Spring Boot 版）：Bean 直接实现 {@code QQBotEventHandler<具体事件>}，
 * 事件类型由泛型参数解析，不需要再写注解。
 *
 * <p>适合"一个 Bean 就只处理一种事件"的简单场景；同一 Bean 要处理多种事件时改用
 * {@code @QQBotListener} 方法注解。泛型必须是具体事件类型，写成 {@code QQBotEventHandler<BotEvent>}
 * 会在启动阶段直接报错。</p>
 */
@Component
public class GroupMessageCounter implements QQBotEventHandler<GroupMessageCreateEvent> {

    private static final Logger log = LoggerFactory.getLogger(GroupMessageCounter.class);

    private final AtomicLong count = new AtomicLong();

    /** 泛型参数即订阅范围：这里等价于 {@code @QQBotListener(GroupMessageCreateEvent.class)}。 */
    @Override
    public void onEvent(GroupMessageCreateEvent event) {
        log.info("(接口式) 群普通消息累计 {} 条，本条 group={}", count.incrementAndGet(), event.getGroupOpenid());
    }

    /** 需要上下文时连这个重载一起覆写；不调用它就收不到事件（框架只会调用双参数版本）。 */
    @Override
    public void onEvent(GroupMessageCreateEvent event, EventContext ctx) {
        if (ctx.isBlocked()) {
            log.debug("本条消息已被 {} 拦下：{}", ctx.blockedBy(), ctx.blockReason());
            return;
        }
        onEvent(event);
    }
}
