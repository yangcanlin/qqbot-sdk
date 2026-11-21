package cn.meilinkj.qqbot.spring;

import cn.meilinkj.qqbot.runtime.QQBotConfigSource;
import cn.meilinkj.qqbot.runtime.QQBotManager;
import cn.meilinkj.qqbot.spring.annotation.QQBotSubscriptionRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Spring Boot 3 自动装配（2.0+）：
 * <ul>
 *   <li>{@code qqbot.bots.*} 逐台生成实例定义，缺省字段继承 {@code qqbot.shared.*}</li>
 *   <li>{@link QQBotManager} 管理多台机器人实例，支持运行时动态增删改</li>
 *   <li>{@link QQBotConfigSource} 配置源：默认用内存源承载 properties，业务方可自行提供
 *       数据库/配置中心实现接管</li>
 *   <li>扫描 {@code @QQBotListener}/{@code @QQBotInterceptor}/{@code @QQBotLifecycle} 注解方法、
 *       {@code QQBotListener<事件>}/{@code QQBotInterceptor<事件>} 接口 Bean 与 {@code QQBotPlugin} Bean，
 *       按插件形式装到匹配的实例上，新增实例自动补装</li>
 *   <li>{@code qqbot.attach-at-startup=true}（默认）时应用就绪后挂载配置源并按各台 autoStart 连接；
 *       {@code qqbot.bots} 一段都没写则跳过挂载，实例留待运行期动态添加</li>
 * </ul>
 */
@AutoConfiguration
@EnableConfigurationProperties(QQBotProperties.class)
@ConditionalOnProperty(prefix = "qqbot", name = "enabled", matchIfMissing = true)
public class QQBotAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(QQBotAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean
    public QQBotManager qqBotManager() {
        return new QQBotManager();
    }

    @Bean
    @ConditionalOnMissingBean(QQBotConfigSource.class)
    public PropertiesQQBotConfigSource qqBotConfigSource(QQBotProperties properties) {
        properties.validate();
        return new PropertiesQQBotConfigSource(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public QQBotSubscriptionRegistrar qqBotSubscriptionRegistrar(ObjectProvider<QQBotManager> managerProvider) {
        return new QQBotSubscriptionRegistrar(managerProvider);
    }

    /**
     * 应用就绪后挂载配置源：此时所有 Bean 已就绪，订阅已装配，实例才建立连接。
     *
     * <p>{@code qqbot.bots} 一段都没写时不挂 properties 配置源：让管理器保持"无配置源"状态，
     * 运行期 {@code manager.add(...)} 加进来的机器人才不会被后续同步覆盖掉。</p>
     */
    @Bean
    @ConditionalOnMissingBean(name = "qqBotAttachRunner")
    public ApplicationRunner qqBotAttachRunner(QQBotManager manager, QQBotConfigSource source,
                                                QQBotProperties properties,
                                                ObjectProvider<QQBotSubscriptionRegistrar> registrarProvider) {
        return args -> {
            if (!properties.isAttachAtStartup()) {
                return;
            }
            if (source instanceof PropertiesQQBotConfigSource && properties.getBots().isEmpty()) {
                log.info("qqbot.bots 未配置机器人实例：应用以零实例启动，运行期用 QQBotManager.add(...) "
                        + "或自行提供可变 QQBotConfigSource 添加机器人");
                return;
            }
            manager.attach(source);
            QQBotSubscriptionRegistrar registrar = registrarProvider.getIfAvailable();
            if (registrar != null) {
                // 实例清单到这里才确定，注解里的 bots= 有没有写错要等这一步才核对得出
                Set<String> known = new LinkedHashSet<>(manager.names());
                source.load().forEach(definition -> known.add(definition.name()));
                registrar.validateDeclaredBots(known, properties.isFailOnUnknownBots());
            }
        };
    }
}
