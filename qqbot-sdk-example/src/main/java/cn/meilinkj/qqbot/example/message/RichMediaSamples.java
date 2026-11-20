package cn.meilinkj.qqbot.example.message;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.api.request.ChannelMessageRequest;
import cn.meilinkj.qqbot.api.request.MessageRequest;
import cn.meilinkj.qqbot.api.response.MediaUploadResponse;
import cn.meilinkj.qqbot.api.response.SendMessageResponse;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.model.channel.Message;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * 【发文件】群聊富媒体三种上传姿势，以及频道侧的 multipart 直传图片。
 *
 * <p>群聊富媒体的官方流程是"先传得到 {@code file_info}，再带 {@code msg_type=7} 发消息"，
 * SDK 把这两步收敛在一个方法里，按体积自动选择：</p>
 *
 * <ol>
 *   <li>{@code sendImageByUrl} / {@code uploadMedia}：URL 方式，平台代拉；</li>
 *   <li>{@code uploadBinary}：二进制直传，官方建议 ≤5MB；</li>
 *   <li>{@code uploadChunked}：分片上传（prepare → PUT 分片 → finish → 合并），大文件推荐；</li>
 *   <li>{@code uploadFile}：本地文件封装，≤5MB 自动走直传，否则自动走分片。</li>
 * </ol>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.message.RichMediaSamples \
 *   -Dexec.args="群ID /绝对路径/报表.pdf [子频道ID]"
 * </pre>
 */
public final class RichMediaSamples {

    /** 官方 file_type：1=图片 2=视频 3=语音 4=文件 */
    private static final int FILE_TYPE_FILE = 4;

    private static final Logger log = LoggerFactory.getLogger(RichMediaSamples.class);

    private RichMediaSamples() {
    }

    public static void main(String[] args) throws IOException {
        String groupOpenid = BotEnv.arg(args, 0, "RichMediaSamples <group_openid> <file_path> [channel_id]");
        Path file = Path.of(BotEnv.arg(args, 1, "RichMediaSamples <group_openid> <file_path> [channel_id]"));
        String channelId = args.length > 2 ? args[2] : null;
        QQBotConfig config = BotEnv.config("main");

        try (QQBotClient client = new QQBotClient(config)) {
            byUrl(client, groupOpenid);
            localFile(client, groupOpenid, file);
            if (channelId != null && !channelId.isBlank()) {
                channelMultipartImage(client, channelId, file);
            }
        }
    }

    /** 1) URL 方式：图片外链直接发（平台会拉取并转存）。 */
    private static void byUrl(QQBotClient client, String groupOpenid) {
        SendMessageResponse sent = client.group().sendImageByUrl(groupOpenid, "https://example.com/kline.png");
        log.info("[URL 图片] message_id={}", sent == null ? "无（可能待审核）" : sent.getId());
    }

    /** 2) 本地文件：SDK 按大小自动选直传或分片，拿到 file_info 后发文件消息。 */
    private static void localFile(QQBotClient client, String groupOpenid, Path file) throws IOException {
        long size = java.nio.file.Files.size(file);
        MediaUploadResponse uploaded = client.group().uploadFile(groupOpenid, FILE_TYPE_FILE, file);
        log.info("[本地文件] size={}B file_uuid={} ttl={}s", size, uploaded.getFileUuid(), uploaded.getTtl());

        SendMessageResponse sent = client.group().sendMessage(groupOpenid, MessageRequest.media(uploaded.getFileInfo()));
        log.info("[本地文件] 消息已提交 message_id={}", sent == null ? "无（可能待审核）" : sent.getId());
    }

    /**
     * 3) 频道侧 multipart 直传：官方 {@code file_image} 专有参数，图片字节直接进表单，
     * 不需要先换 file_info。{@code request} 传 null 表示只发图片。
     */
    private static void channelMultipartImage(QQBotClient client, String channelId, Path file) throws IOException {
        byte[] bytes = java.nio.file.Files.readAllBytes(Objects.requireNonNull(file));
        Message message = client.channel().sendImageFile(channelId, file.getFileName().toString(), bytes,
                ChannelMessageRequest.text("这是本频道的截图"));
        log.info("[频道直传] message_id={} 内容长度={}", message.getId(), bytes.length);
    }
}
