package cn.meilinkj.qqbot.example.plugin;

import cn.meilinkj.qqbot.core.event.QQBotScope;
import cn.meilinkj.qqbot.core.event.message.C2CMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupMessageCreateEvent;
import cn.meilinkj.qqbot.plugin.QQBotPlugin;
import cn.meilinkj.qqbot.runtime.QQBot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 回声插件：群@消息与单聊消息原样回一句，用来验证"事件自带来源实例"。
 *
 * <p>回复用 {@code event.bot().client()}，用的是<b>收到这条消息的那台机器人</b>的凭证，
 * 主力与备机同时在线也不会串号。</p>
 *
 * <p>{@code partitionByConversation()}：同一个群的事件严格串行，不同群各走各的通道，
 * 一个慢回复只堵住它自己那条队列。</p>
 */
public class EchoPlugin implements QQBotPlugin {

    private static final Logger log = LoggerFactory.getLogger(EchoPlugin.class);

    @Override
    public String id() {
        return "echo";
    }

    @Override
    public int order() {
        return 100;
    }

    @Override
    public void bind(QQBotScope scope) {
        scope.on(GroupAtMessageCreateEvent.class)
                .partitionByConversation()
                .register(event -> {
                    log.info("[{}] 群@消息 group={} msgId={} content={}", event.botName(),
                            event.getGroupOpenid(), event.getId(), event.getContent());
                    event.bot().client().group()
                            .replyText(event.getGroupOpenid(), event.getId(), "回声: " + event.getContent());
                });

        scope.on(C2CMessageCreateEvent.class)
                .register(event -> {
                    String userOpenid = event.getAuthor().getUserOpenid();
                    log.info("[{}] 单聊消息 user={} msgId={} content={}", event.botName(),
                            userOpenid, event.getId(), event.getContent());
                    event.bot().client().c2c().replyText(userOpenid, event.getId(), "回声: " + event.getContent());
                });

        // 群普通消息（没@机器人）只统计不回复：展示同一插件里多条不同顺序的登记
        scope.on(GroupMessageCreateEvent.class)
                .register(event -> log.debug("[{}] 群普通消息 group={} content={}", event.botName(),
                        event.getGroupOpenid(), event.getContent()));

        // 未建模事件兜底：按官方事件名直接拿原始事件体 d
        scope.onRaw("GROUP_ADD_ROBOT", node -> log.info("机器人被添加进群（原始事件）{}", node));
    }

    @Override
    public void onEnable(QQBot bot) {
        log.info("[{}] 回声插件已启用（备机模式下业务事件仍会被丢弃）", bot.name());
    }
}
