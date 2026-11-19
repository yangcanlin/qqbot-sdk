package cn.meilinkj.qqbot.example.plugin;

import cn.meilinkj.qqbot.core.event.Decision;
import cn.meilinkj.qqbot.core.event.QQBotScope;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.plugin.QQBotPlugin;
import cn.meilinkj.qqbot.runtime.QQBot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 黑名单插件：群消息进处理器之前先判定，命中就拦下，后面的签到、回声都收不到这条消息。
 *
 * <p>{@code order()} 决定它在回声插件（100）之前执行；插件内登记的处理器与拦截器
 * 默认继承这个顺序，不必逐条再写。</p>
 *
 * <p>{@code failClosed(true)}：判定本身抛异常时按"拦下"处理，宁可少回一条也不要把
 * 黑名单的消息放出去广播。权限类拦截器建议都开着。</p>
 */
public class BlacklistPlugin implements QQBotPlugin {

    private static final Logger log = LoggerFactory.getLogger(BlacklistPlugin.class);

    private final Set<String> blocked = ConcurrentHashMap.newKeySet();

    @Override
    public String id() {
        return "blacklist";
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public void bind(QQBotScope scope) {
        scope.intercept(GroupAtMessageCreateEvent.class)
                .failClosed(true)
                .partitionByConversation()
                .register((event, ctx) -> {
                    String member = event.getAuthor() == null ? null : event.getAuthor().getMemberOpenid();
                    if (member == null || !blocked.contains(member)) {
                        return Decision.proceed();
                    }
                    ctx.put("blacklist-hit", member);
                    log.info("[{}] 拦下黑名单成员 group={} member={}", ctx.bot().name(),
                            event.getGroupOpenid(), member);
                    return Decision.block("黑名单成员");
                });
    }

    @Override
    public void onEnable(QQBot bot) {
        log.info("[{}] 黑名单插件已启用，已拉黑 {} 人", bot.name(), blocked.size());
    }

    @Override
    public void onDisable(QQBot bot) {
        // 停用与卸载都会走到这里：停用时登记仍在只是关了开关，卸载时登记已被撤销
        log.info("[{}] 黑名单判定已停止", bot.name());
    }

    /** 拉黑：立即对已连接的每台机器人生效，不需要重启。 */
    public void block(String memberOpenid) {
        blocked.add(memberOpenid);
    }

    public void unblock(String memberOpenid) {
        blocked.remove(memberOpenid);
    }

    public boolean isBlocked(String memberOpenid) {
        return blocked.contains(memberOpenid);
    }
}
