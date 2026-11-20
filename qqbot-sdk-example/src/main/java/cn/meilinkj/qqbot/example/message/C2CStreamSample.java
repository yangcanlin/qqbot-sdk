package cn.meilinkj.qqbot.example.message;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.api.request.StreamMessageRequest;
import cn.meilinkj.qqbot.api.response.StreamMessageResponse;
import cn.meilinkj.qqbot.api.response.UserInfo;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 【发消息】单聊侧：输入中提示、流式打字机、主动消息、用户基本信息。
 *
 * <p>流式接口的官方口径：首片不带 {@code stream_msg_id}，响应里的 {@code id} 就是它；
 * 后续分片携带该 ID 并把 {@code index} 递增；结束片把 {@code input_state} 置 10。
 * 50 QPS，改前缀要用 replace 模式否则 40007。</p>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.message.C2CStreamSample \
 *   -Dexec.args="用户openid 触发消息的msg_id"
 * </pre>
 *
 * <p>{@code msg_id} 从单聊事件里复制；留空则跳过流式段，只跑主动消息。</p>
 */
public final class C2CStreamSample {

    private static final Logger log = LoggerFactory.getLogger(C2CStreamSample.class);

    private C2CStreamSample() {
    }

    public static void main(String[] args) {
        String userOpenid = BotEnv.arg(args, 0, "C2CStreamSample <user_openid> [msg_id]");
        String msgId = args.length > 1 ? args[1] : null;
        QQBotConfig config = BotEnv.config("main");

        try (QQBotClient client = new QQBotClient(config)) {
            UserInfo user = client.c2c().getUserInfo(userOpenid);
            log.info("用户={} 允许主动消息={} 头像={}", user.getUsername(), user.getAllowProactiveMsg(),
                    user.getAvatar());

            typewriter(client, userOpenid, msgId);

            client.c2c().sendText(userOpenid, "这是一条主动单聊消息（受平台主动消息配额约束）");
            log.info("主动消息已提交");
        }
    }

    /**
     * 打字机效果：先亮"输入中"，再分片追加，最后一片置结束态。
     * 分片之间有间隔，避免撞 50 QPS 与 50002 频控。
     */
    private static void typewriter(QQBotClient client, String userOpenid, String msgId) {
        if (msgId == null || msgId.isBlank()) {
            log.info("未提供 msg_id，跳过流式示例");
            return;
        }
        client.c2c().sendInputNotify(userOpenid, 10);

        List<String> chunks = List.of("正在", "汇总", "今日", "行情", "…");
        StreamMessageRequest request = StreamMessageRequest.appendText(msgId, chunks.get(0));
        StreamMessageResponse first = client.c2c().sendStream(userOpenid, request);
        String streamMsgId = first.getId();
        log.info("流式首片完成 stream_msg_id={} 剩余可填={}", streamMsgId, first.getRemainMsgLen());

        int index = 1;
        for (String chunk : chunks.subList(1, chunks.size())) {
            sleepQuietly(200);
            request.setStreamMsgId(streamMsgId)
                    .setInputMode(StreamMessageRequest.INPUT_MODE_APPEND)
                    .setContentRaw(chunk)
                    .setIndex(index++);
            client.c2c().sendStream(userOpenid, request);
        }

        sleepQuietly(200);
        client.c2c().sendStream(userOpenid, request.setStreamMsgId(streamMsgId)
                .setContentRaw("")
                .setIndex(index)
                .finish());
        log.info("流式消息已结束 input_state=10");
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
