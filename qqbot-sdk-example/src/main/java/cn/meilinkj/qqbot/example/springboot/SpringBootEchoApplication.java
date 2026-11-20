package cn.meilinkj.qqbot.example.springboot;

import cn.meilinkj.qqbot.runtime.QQBotManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * Spring Boot 版回声机器人：只需要 {@code application.yml} 里配好 {@code qqbot.bots.*}，
 * 订阅用注解（{@code listener/} 包），不用手写任何 {@code QQBotClient} 生命周期代码。
 *
 * <p>装配顺序（{@code QQBotAutoConfiguration}）：</p>
 * <ol>
 *   <li>容器就绪阶段扫描 {@code @QQBotListener}/{@code @QQBotInterceptor}/{@code @QQBotLifecycle} 方法、
 *       {@code QQBotEventHandler}/{@code QQBotEventInterceptor} 接口 Bean 与 {@code QQBotPlugin} Bean，
 *       合成插件登记好；</li>
 *   <li>{@code ApplicationRunner} 阶段（应用就绪后）才把配置源挂到 {@link QQBotManager}，
 *       实例在这一步才建立连接——所以第一条事件一定不会丢订阅。</li>
 * </ol>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.springboot.SpringBootEchoApplication
 * </pre>
 */
@SpringBootApplication
public class SpringBootEchoApplication {

    private static final Logger log = LoggerFactory.getLogger(SpringBootEchoApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(SpringBootEchoApplication.class, args);
    }

    /** 启动完成后打一份实例与订阅快照，排查"订阅到底装上了没有"最有用。 */
    @Bean
    ApplicationRunner printSnapshot(QQBotManager manager) {
        return args -> {
            log.info("当前实例：{}", manager.names());
            log.info("\n{}", manager.describe());
        };
    }
}
