package cn.meilinkj.qqbot.example.springboot.listener;

import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.event.EventContext;
import cn.meilinkj.qqbot.core.event.message.C2CMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupMessageCreateEvent;
import cn.meilinkj.qqbot.spring.annotation.QQBotListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 注解式订阅（Spring Boot 版）：方法上写 {@link QQBotListener}，容器扫描后自动装成插件。
 *
 * <p>要点：</p>
 * <ul>
 *   <li>事件类型可以不写，SDK 按第一个参数类型推断；参数是基类 {@link BotEvent} 时必须显式列出类型；</li>
 *   <li>回复一律用 {@code event.bot().client()}——事件自带来源实例，多台机器人不会串凭证；</li>
 *   <li>Bean 上的 {@code @Order} 是本插件的顺序，方法没写 {@code order} 时继承它；</li>
 *   <li>这些登记会合成一个 id 为 Bean 名（{@code echoListener}）的插件，
 *       可运行期整体停用：{@code bot.plugins().disable("echoListener")}。</li>
 * </ul>
 */
@Component
@Order(100)
public class EchoListener {

    private static final Logger log = LoggerFactory.getLogger(EchoListener.class);

    /** 最简形态：一个事件参数，事件类型取参数类型。 */
    @QQBotListener(GroupAtMessageCreateEvent.class)
    public void onGroupAtMessage(GroupAtMessageCreateEvent event) {
        log.info("群@消息 bot={} group={} content={}",
                event.botName(), event.getGroupOpenid(), event.getContent());
        event.bot().client().group()
                .replyText(event.getGroupOpenid(), event.getId(), "回声: " + event.getContent());
    }

    /** 双参数形态：第二个参数给 EventContext，可以读拦截器写入的属性与本事件耗时。 */
    @QQBotListener
    public void onC2CMessage(C2CMessageCreateEvent event, EventContext ctx) {
        String userOpenid = event.getAuthor().getUserOpenid();
        log.info("单聊消息 bot={} user={} 分发耗时={}ms", event.botName(), userOpenid, ctx.elapsedMillis());
        event.bot().client().c2c().replyText(userOpenid, event.getId(), "回声: " + event.getContent());
    }

    /** 一条方法订阅多种事件；限定只挂在名为 main 的实例上（名字写错会在启动后告警）。 */
    @QQBotListener(value = {GroupMessageCreateEvent.class, C2CMessageCreateEvent.class},
            bots = "main", byConversation = true)
    public void countQuietMessage(BotEvent event, EventContext ctx) {
        log.debug("普通消息 event={} 是否被拦下={}", event.getEventType(), ctx.isBlocked());
    }
}
