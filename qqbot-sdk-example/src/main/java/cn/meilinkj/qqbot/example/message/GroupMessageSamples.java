package cn.meilinkj.qqbot.example.message;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.api.response.SendMessageResponse;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.api.request.MessageMarkdown;
import cn.meilinkj.qqbot.api.request.MessageRequest;
import cn.meilinkj.qqbot.api.support.InlineContent;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 【发消息】群聊侧的各种消息形态：文本、内嵌格式、Markdown、素材引图、撤回。
 *
 * <p>这些是<b>接口调用</b>，不需要连网关，跑起来即用即退。群 ID 用命令行传入
 * （从 {@code GROUP_AT_MESSAGE_CREATE} 事件日志里复制 {@code group_openid}）。</p>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.message.GroupMessageSamples \
 *   -Dexec.args="群ID"
 * </pre>
 */
public final class GroupMessageSamples {

    private static final Logger log = LoggerFactory.getLogger(GroupMessageSamples.class);

    private GroupMessageSamples() {
    }

    public static void main(String[] args) {
        String groupOpenid = BotEnv.arg(args, 0, "GroupMessageSamples <group_openid>");
        QQBotConfig config = BotEnv.config("main");

        try (QQBotClient client = new QQBotClient(config)) {
            plainText(client, groupOpenid);
            inlineFormats(client, groupOpenid);
            markdownWithMaterialImage(client, groupOpenid);
            customTemplate(client, groupOpenid);
        }
    }

    /** 1) 纯文本：主动消息，不依赖事件。 */
    private static void plainText(QQBotClient client, String groupOpenid) {
        SendMessageResponse sent = client.group().sendText(groupOpenid, "美林网络科技 · SDK 文本消息示例");
        log.info("[文本] message_id={}", sent == null ? "无（可能进入审核）" : sent.getId());
    }

    /**
     * 2) 内嵌格式：@全体成员、@某人、指令文本、话题标签。
     * 只有官方最新标签写法；@全体成员需机器人群管理员。
     */
    private static void inlineFormats(QQBotClient client, String groupOpenid) {
        String content = "【公告】" + InlineContent.atEveryone() + " 今晚 20:00 例会"
                + "\n点名：" + InlineContent.atUser("OPENID_OF_MEMBER")
                + "\n快捷指令：" + InlineContent.cmdEnter("签到")
                + "\n可填参数指令：" + InlineContent.cmdInput("查询", "输入群号", true);
        client.group().sendText(groupOpenid, content);
        log.info("[内嵌格式] 已发送，注意 @全体成员 需群管理员，否则返回权限类错误");
    }

    /**
     * 3) Markdown + 平台素材引图：先把图片上传成素材拿 qqbot-media:// 引用，再拼进 Markdown。
     * 素材链接与机器人绑定，A 机器人上传的图不能给 B 机器人用。
     */
    private static void markdownWithMaterialImage(QQBotClient client, String groupOpenid) {
        byte[] png = tinyPng();
        var material = client.material().uploadImage("sample.png", png);
        String image = client.material().markdownImage("示例图", 800, 400, material.getUrl());
        String markdown = "**分时走势**\n" + image + "\n> 数据由 SDK 素材管理接口上传";

        client.group().sendMessage(groupOpenid, MessageRequest.markdown(MessageMarkdown.ofContent(markdown)));
        log.info("[素材引图 Markdown] image_id={} ttl={}", material.getImageId(), material.getTtl());

        // 用完删掉释放数量配额（单机器人默认 100 张，超限报 40035007）
        log.info("[素材列表] 共 {} 张", client.material().listImages().getTotal());
        client.material().deleteImage(material.getImageId());
    }

    /**
     * 4) 官方模板 Markdown：template_id + params。模板需在平台侧配置，
     * 自定义模板走 {@code setCustomTemplateId}。
     */
    private static void customTemplate(QQBotClient client, String groupOpenid) {
        MessageMarkdown markdown = new MessageMarkdown()
                .setTemplateId(1)
                .setParams(List.of(
                        new MessageMarkdown.Param("title", List.of("K线日报")),
                        new MessageMarkdown.Param("sub-title", List.of("2026-11-21"))));
        client.group().sendMessage(groupOpenid, MessageRequest.markdown(markdown));
        log.info("[模板 Markdown] 已提交，模板 ID 与参数需在平台后台存在才会渲染");
    }

    /** 1x1 透明 PNG 的字节，仅用于演示上传流程；换成任意真实图片即可。 */
    private static byte[] tinyPng() {
        return new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
                (byte) 0x89, 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00,
                0x00, 0x05, 0x00, 0x01, (byte) 0x0D, 0x0A, (byte) 0xB4, 0x29, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E,
                0x44, (byte) 0xAE, (byte) 0x42, 0x60, (byte) 0x82};
    }
}
