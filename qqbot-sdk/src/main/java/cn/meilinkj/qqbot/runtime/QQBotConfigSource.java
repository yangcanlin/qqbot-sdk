package cn.meilinkj.qqbot.runtime;

import java.util.List;

/**
 * 机器人实例配置源 SPI（2.0+）：把"有哪些机器人"这件事交给宿主决定。
 *
 * <p>SDK 内置 {@link InMemoryQQBotConfigSource}（运行时手工增删）与 Spring Boot Starter 的
 * {@code qqbot.bots.*} 配置绑定；需要从数据库、配置中心或管理平台读取时实现本接口，
 * 交给 {@link QQBotManager#attach(QQBotConfigSource)} 即可。</p>
 *
 * <pre>{@code
 * public class DatabaseQQBotConfigSource implements QQBotConfigSource {
 *     public List<QQBotDefinition> load() {
 *         return repository.findAllEnabled().stream().map(DbBot::toDefinition).toList();
 *     }
 *
 *     // 可选：配置变更后主动推送，管理器会做增量同步
 *     public void onChange(QQBotConfigChangeListener listener) {
 *         watcher.register(event -> listener.definitionsChanged(load()));
 *     }
 * }
 * }</pre>
 */
public interface QQBotConfigSource {

    /** 读取当前全部实例定义；重复的名字会在同步时报错。 */
    List<QQBotDefinition> load();

    /**
     * 注册变更回调。默认实现什么都不做，即只在 {@link QQBotManager#attach} 时同步一次；
     * 需要热更新时覆盖本方法，并在配置变化时调用回调给出<b>全量</b>定义。
     */
    default void onChange(QQBotConfigChangeListener listener) {
    }
}
