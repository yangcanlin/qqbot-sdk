package cn.meilinkj.qqbot.runtime;

import java.util.List;

/** 配置源变更回调（2.0+）：参数为变更后的全量实例定义。 */
@FunctionalInterface
public interface QQBotConfigChangeListener {

    void definitionsChanged(List<QQBotDefinition> definitions);
}
