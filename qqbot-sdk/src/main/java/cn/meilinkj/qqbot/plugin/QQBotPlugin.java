package cn.meilinkj.qqbot.plugin;

import cn.meilinkj.qqbot.core.event.QQBotScope;
import cn.meilinkj.qqbot.runtime.QQBot;

/**
 * 机器人功能插件（2.0+）：一个可命名、可排序、可动态装卸的功能单元。
 *
 * <p>插件把"订阅与拦截"集中在 {@link #bind(QQBotScope)} 里声明，注册表据此在事件总线上
 * 开一个以插件 id 命名的作用域；停用或卸载时该作用域内全部登记一起撤销，
 * 不会出现"插件关了、它的拦截规则还留着"。</p>
 *
 * <pre>{@code
 * public class BlacklistPlugin implements QQBotPlugin {
 *     public String id() { return "blacklist"; }
 *     public int order() { return 10; }          // 在签到插件（order=100）之前判定
 *
 *     public void bind(QQBotScope scope) {
 *         scope.intercept(GroupMessageCreateEvent.class)
 *              .failClosed(true)
 *              .partitionByConversation()
 *              .register((e, ctx) -> store.contains(e.getMemberOpenid())
 *                      ? Decision.block("黑名单成员") : Decision.proceed());
 *     }
 * }
 *
 * bot.plugins().register(new BlacklistPlugin());   // 装
 * bot.plugins().disable("blacklist");              // 停（在跑的事件跑完）
 * bot.plugins().unregister("blacklist");           // 卸
 * }</pre>
 *
 * <p>同一个插件实例可以装到多台机器人上：它拿到的事件自带 {@code e.bot()}，
 * 回复时用来源实例的凭证即可。多台机器人上的启停相互独立。</p>
 */
public interface QQBotPlugin {

    /** 插件唯一标识，在同一台机器人上不可重复；建议使用小写字母加短横线，如 {@code check-in}。 */
    String id();

    /**
     * 插件在链路中的默认顺序：数字小的先执行。
     *
     * <p>{@link #bind(QQBotScope)} 里没有显式写 {@code order(...)} 的登记会继承这个值，
     * 因此拦截链的整体次序按插件 order 排；需要在插件内部再细分时才单独指定。</p>
     */
    default int order() {
        return 0;
    }

    /**
     * 是否为不可停用的安全类插件。声明为 true 时 {@code disable}/{@code unregister} 直接报错，
     * 防止运维误操作把黑名单、权限校验这类前置拦截关掉。默认 false。
     */
    default boolean required() {
        return false;
    }

    /**
     * 声明订阅与拦截。只允许调用 {@code scope} 上的登记方法，不要在这里做阻塞初始化
     * （需要初始化请放到 {@link #onEnable(QQBot)}）。
     *
     * <p>抛异常视为插件装不上：注册表会撤销本次登记并向调用方抛出。</p>
     */
    void bind(QQBotScope scope);

    /** 装上或从停用状态恢复后调用，用于准备连接、预热缓存。异常会回滚本次安装。 */
    default void onEnable(QQBot bot) {
    }

    /**
     * 停用或卸载前调用，用于收尾（刷写计数、关闭线程）。
     *
     * <p>语义是"不再接新事件，在跑的跑完"：调用本钩子之前登记已经关闭开关，
     * 已经排队的事件仍会执行完。本钩子异常只记日志，不影响卸载；
     * 超过 5 秒未返回会告警并继续，钩子内不要再回调注册表。</p>
     */
    default void onDisable(QQBot bot) {
    }
}
