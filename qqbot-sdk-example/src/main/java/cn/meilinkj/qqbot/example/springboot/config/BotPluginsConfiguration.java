package cn.meilinkj.qqbot.example.springboot.config;

import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.example.plugin.BlacklistPlugin;
import cn.meilinkj.qqbot.plugin.QQBotPlugin;
import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotManager;
import cn.meilinkj.qqbot.runtime.QQBotManagerListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 插件 Bean 与接口式生命周期回调的装配（Spring Boot 版）。
 *
 * <p>starter 会自动安装容器里的 {@link QQBotPlugin} Bean，装配时机在容器就绪阶段、
 * 实例创建之前，所以连接建立那一刻订阅已经就位；后续 {@code manager.add()} 动态新增的实例
 * 也会被补装同一个插件 Bean。要按功能整体停用：{@code bot.plugins().disable("echo")}。</p>
 *
 * <p>注意 {@link GatewayLifecycleListener} <b>不在</b>自动装配范围内：注解式
 * {@code @QQBotLifecycle} 会被扫描，接口式回调需要自己挂到每台实例上，本类的
 * {@link InterfaceLifecycleBridge} 就是这件事的写法。</p>
 */
@Configuration(proxyBeanMethods = false)
public class BotPluginsConfiguration {

    /**
     * 黑名单插件 Bean：拦截类能力做成插件最省事。
     * （同理也可以把 {@code plugin/EchoPlugin} 声明成 Bean；本例的回声已由注解式
     * {@code EchoListener} 承担，两者同时装会重复回复，所以只装一个。）
     */
    @Bean
    public BlacklistPlugin blacklistPlugin() {
        return new BlacklistPlugin();
    }

    /**
     * 接口式生命周期回调桥：新实例创建时挂一条 {@code GatewayLifecycleListener}。
     * 构造阶段就注册监听，因此不会漏掉 {@code qqbot.attach-at-startup} 建的第一批实例。
     */
    @Bean
    public InterfaceLifecycleBridge interfaceLifecycleBridge(QQBotManager manager) {
        return new InterfaceLifecycleBridge(manager);
    }

    static class InterfaceLifecycleBridge implements QQBotManagerListener {

        private static final Logger log = LoggerFactory.getLogger(InterfaceLifecycleBridge.class);

        InterfaceLifecycleBridge(QQBotManager manager) {
            manager.addListener(this);
            manager.bots().forEach(this::attach);
        }

        @Override
        public void onBotAdded(QQBot bot) {
            attach(bot);
        }

        private void attach(QQBot bot) {
            bot.client().onGatewayLifecycle(new GatewayLifecycleListener() {
                @Override
                public void onConnected(String sessionId, boolean resumed) {
                    log.info("[{}] （接口式）网关就绪 session={} resumed={}", bot.name(), sessionId, resumed);
                }

                @Override
                public void onFatal(int code, String message) {
                    log.error("[{}] （接口式）不可恢复错误 code={} message={}", bot.name(), code, message);
                }
            });
        }
    }
}
