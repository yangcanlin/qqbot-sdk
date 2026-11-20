package cn.meilinkj.qqbot.example.gettingstarted;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.event.message.C2CMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.core.gateway.Intents;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;

/**
 * 【第一步】最小可运行机器人：一条连接、两个订阅、原样回声。
 *
 * <p>不涉及多实例与插件，用 {@link QQBotClient} 直连即可，适合验证凭证、intents 与网络。</p>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java -Dexec.mainClass=cn.meilinkj.qqbot.example.gettingstarted.HelloGroupBot
 * </pre>
 *
 * <p>然后在测试群里 @机器人 说一句话，或在机器人单聊里发一句，控制台会打出回声结果。</p>
 */
public final class HelloGroupBot {

    private static final Logger log = LoggerFactory.getLogger(HelloGroupBot.class);

    private HelloGroupBot() {
    }

    public static void main(String[] args) throws InterruptedException {
        QQBotConfig config = BotEnv.config("main", Intents.GROUP_AND_C2C_EVENT);

        try (QQBotClient client = new QQBotClient(config)) {
            client.bus().on(GroupAtMessageCreateEvent.class).register(event -> {
                log.info("群@消息 group={} 内容={}", event.getGroupOpenid(), event.getContent());
                client.group().replyText(event.getGroupOpenid(), event.getId(), "收到: " + event.getContent());
            });

            client.bus().on(C2CMessageCreateEvent.class).register(event -> {
                String userOpenid = event.getAuthor().getUserOpenid();
                log.info("单聊消息 用户={} 内容={}", userOpenid, event.getContent());
                client.c2c().replyText(userOpenid, event.getId(), "收到: " + event.getContent());
            });

            client.onGatewayLifecycle(new GatewayLifecycleListener() {
                @Override
                public void onConnected(String sessionId, boolean resumed) {
                    log.info("网关就绪 session={} resumed={}，去群里 @机器人 试试吧", sessionId, resumed);
                }

                @Override
                public void onFatal(int code, String message) {
                    log.error("网关不可恢复 code={}：{}（修复后需重新启动进程或调用 start()）", code, message);
                }
            });

            CountDownLatch exit = new CountDownLatch(1);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("正在退出…");
                exit.countDown();
            }, "hello-bot-shutdown"));

            client.start();
            exit.await();
        }
    }
}
