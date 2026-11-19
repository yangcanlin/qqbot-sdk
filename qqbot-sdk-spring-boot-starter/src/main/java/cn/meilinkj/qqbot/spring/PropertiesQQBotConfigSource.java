package cn.meilinkj.qqbot.spring;

import cn.meilinkj.qqbot.runtime.QQBotConfigSource;
import cn.meilinkj.qqbot.runtime.QQBotDefinition;

import java.util.List;
import java.util.Objects;

/**
 * properties 配置源（2.0+）：把 {@code qqbot.bots.*} 读出成实例定义。
 *
 * <p>配置文件本身不会热更新，需要"运行时增删机器人"时改用
 * {@link cn.meilinkj.qqbot.runtime.InMemoryQQBotConfigSource}，或自行实现
 * {@link QQBotConfigSource} 接管（数据库、配置中心、管理平台接口）。</p>
 */
public class PropertiesQQBotConfigSource implements QQBotConfigSource {

    private final QQBotProperties properties;

    public PropertiesQQBotConfigSource(QQBotProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties 不能为空");
    }

    @Override
    public List<QQBotDefinition> load() {
        return properties.toDefinitions();
    }
}
