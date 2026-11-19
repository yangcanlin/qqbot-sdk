package cn.meilinkj.qqbot.core.event;

/** 处理器阶段的执行入口（监听器与原始监听共用）。 */
interface Handler {

    void invoke(BotEvent event, EventContext ctx);
}
