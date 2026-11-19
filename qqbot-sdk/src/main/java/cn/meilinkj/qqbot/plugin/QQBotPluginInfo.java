package cn.meilinkj.qqbot.plugin;

import java.time.Instant;
import java.util.Locale;

/**
 * 插件安装快照（2.0+）：注册表对外暴露的只读状态，用于健康检查与管理界面。
 *
 * @param id          插件 id
 * @param order       默认顺序
 * @param required    是否禁止停用/卸载
 * @param enabled     当前是否在收事件
 * @param botName     所在机器人实例名
 * @param className   插件实现类
 * @param handleCount 本次登记产生的订阅/拦截条数
 * @param registeredAt 安装时间
 */
public record QQBotPluginInfo(String id, int order, boolean required, boolean enabled, String botName,
                              String className, int handleCount, Instant registeredAt) {

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "Plugin[%s order=%d %s%s handles=%d since=%s]",
                id, order, enabled ? "启用" : "停用", required ? "/required" : "", handleCount, registeredAt);
    }
}
