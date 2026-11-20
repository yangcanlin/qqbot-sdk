package cn.meilinkj.qqbot.example.manage;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.api.request.ChannelCreateRequest;
import cn.meilinkj.qqbot.api.request.ChannelUpdateRequest;
import cn.meilinkj.qqbot.api.response.Channel;
import cn.meilinkj.qqbot.api.response.Guild;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.exception.ApiException;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;

/**
 * 【频道管理】子频道增删改查，全部走 {@code client.channelManage()}（6 个端点，均 50 QPS）。
 *
 * <p>先把两套 ID 体系分清，这是频道示例最容易踩的坑：本类用频道体系的 {@code guild_id}/
 * {@code channel_id}，跟群聊单聊的 {@code group_openid}/{@code user_openid} 不是一个东西，
 * 拿 openid 去调这里任何接口都会返回参数类错误。</p>
 *
 * <p>真机约束（官方侧，不是 SDK 的限制）：</p>
 * <ul>
 *   <li>创建/修改/删除子频道要<b>机器人在该频道是管理员</b>，且属私域接口，未开权限返回 err_code=11253；</li>
 *   <li>修改（PATCH）只能改 {@code name}/{@code position}/{@code parent_id}/{@code private_type}/
 *       {@code speak_permission} 这五个字段，<b>type 建完不可改</b>；排序与"移动到其它分组"没有独立接口，
 *       同样靠 {@code move} 这两个字段完成；</li>
 *   <li>指定成员可见（{@code private_type=2}）的成员清单只能在<b>创建</b>时通过
 *       {@code private_user_ids} 传，PATCH 不带这个字段；</li>
 *   <li>分组节点（{@code type=4}）官方要求 {@code position >= 2}，SDK 已在
 *       {@link ChannelCreateRequest#category} 里提前拦下；</li>
 *   <li>子频道列表官方无分页参数，一次返回全部，不要按群成员那样循环翻页。</li>
 * </ul>
 *
 * <p>这三个写操作成功后平台会推 CHANNEL_CREATE / CHANNEL_UPDATE / CHANNEL_DELETE 事件，
 * 想收得到要订阅 {@code Intents.GUILDS}（1&lt;&lt;0）并在平台侧勾上对应事件；本类只调 REST，
 * 不建网关连接（{@code start()} 都不需要）。</p>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.manage.ChannelManageSamples \
 *   -Dexec.args="list 频道ID"
 *
 * # 读
 *   -Dexec.args="guild-info 频道ID"                        # 频道详情
 *   -Dexec.args="list 频道ID"                              # 子频道列表（无分页，全量）
 *   -Dexec.args="get 子频道ID"                             # 子频道详情
 *
 * # 建（分组节点必须给 position，且 >= 2）
 *   -Dexec.args="create 频道ID text 新讨论区"
 *   -Dexec.args="create 频道ID text 分区内文字 分组子频道ID"
 *   -Dexec.args="create 频道ID voice 语音房"
 *   -Dexec.args="create 频道ID category 一级分组 2"
 *   -Dexec.args="private-create 频道ID 只给管理员看 用户ID1 用户ID2"   # private_type=2 + 成员清单
 *
 * # 改
 *   -Dexec.args="rename 子频道ID 新名字"
 *   -Dexec.args="move 子频道ID 3 目标分组ID"                # position + parent_id 一起改
 *   -Dexec.args="speak 子频道ID 2"                          # 1 所有人可发言 / 2 管理员+指定成员
 *   -Dexec.args="private 子频道ID 1"                        # 0 公开 / 1 管理员可见 / 2 指定成员可见
 *
 * # 删（先打印详情再删，不可恢复）
 *   -Dexec.args="delete 子频道ID"
 * </pre>
 */
public final class ChannelManageSamples {

    private static final Logger log = LoggerFactory.getLogger(ChannelManageSamples.class);

    private static final String USAGE = "ChannelManageSamples <command> <id> [参数...]，命令见类注释";

    private ChannelManageSamples() {
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            log.warn("用法：{}", USAGE);
            return;
        }
        String command = args[0];
        QQBotConfig config = BotEnv.config("main");

        try (QQBotClient client = new QQBotClient(config)) {
            switch (command) {
                case "guild-info" -> guildInfo(client, BotEnv.arg(args, 1, "guild-info <guild_id>"));
                case "list" -> list(client, BotEnv.arg(args, 1, "list <guild_id>"));
                case "get" -> describe(client.channelManage().getChannel(BotEnv.arg(args, 1, "get <channel_id>")));
                case "create" -> create(client, args);
                case "private-create" -> privateCreate(client, args);
                case "rename" -> describe(client.channelManage().updateChannel(
                        BotEnv.arg(args, 1, "rename <channel_id> <name>"),
                        ChannelUpdateRequest.rename(BotEnv.arg(args, 2, "rename <channel_id> <name>"))));
                case "move" -> describe(client.channelManage().updateChannel(
                        BotEnv.arg(args, 1, "move <channel_id> <position> [parent_id]"),
                        ChannelUpdateRequest.move(
                                Integer.parseInt(BotEnv.arg(args, 2, "move <channel_id> <position> [parent_id]")),
                                args.length > 3 && !args[3].isBlank() ? args[3] : null)));
                case "speak" -> describe(client.channelManage().updateChannel(
                        BotEnv.arg(args, 1, "speak <channel_id> <1|2>"),
                        new ChannelUpdateRequest().setSpeakPermission(
                                Integer.parseInt(BotEnv.arg(args, 2, "speak <channel_id> <1|2>")))));
                case "private" -> describe(client.channelManage().updateChannel(
                        BotEnv.arg(args, 1, "private <channel_id> <0|1|2>"),
                        new ChannelUpdateRequest().setPrivateType(
                                Integer.parseInt(BotEnv.arg(args, 2, "private <channel_id> <0|1|2>")))));
                case "delete" -> delete(client, BotEnv.arg(args, 1, "delete <channel_id>"));
                default -> {
                    log.warn("未知子命令：{}", command);
                    log.warn("用法：{}", USAGE);
                }
            }
        } catch (ApiException e) {
            log.error("接口失败 http={} errCode={} message={} traceId={} body={}",
                    e.getHttpStatus(), e.getErrCode(), e.getMessage(), e.getTraceId(), e.getRawBody());
        }
    }

    /** 频道详情：{@code GET /guilds/{guild_id}}，用来确认 guild_id 拿对了、机器人有没有进去。 */
    private static void guildInfo(QQBotClient client, String guildId) {
        Guild guild = client.channelManage().getGuild(guildId);
        log.info("频道 id={} 名称={} 成员={} 上限={} 群主={} 我的身份={} 加入时间={} 介绍={}",
                guild.getId(), guild.getName(), guild.getMemberCount(), guild.getMaxMembers(),
                guild.getOwnerId(), Boolean.TRUE.equals(guild.getOwner()) ? "群主" : "普通成员",
                guild.getJoinedAt(), guild.getDescription());
    }

    /** 子频道列表：官方无分页，一次全量返回；按 position 排序看结构最直观。 */
    private static void list(QQBotClient client, String guildId) {
        List<Channel> channels = client.channelManage().getChannels(guildId);
        log.info("频道 {} 下共 {} 个子频道（官方此接口不分页）", guildId, channels.size());
        for (Channel channel : channels) {
            log.info("  {}", line(channel));
        }
    }

    /** 建子频道：文字/语音/分组三种；分组必须给 position，文字可以挂到某个分组下。 */
    private static void create(QQBotClient client, String[] args) {
        String guildId = BotEnv.arg(args, 1, "create <guild_id> <text|voice|category> <name> [position|parent_id]");
        String kind = BotEnv.arg(args, 2, "create <guild_id> <text|voice|category> <name> [position|parent_id]");
        String name = BotEnv.arg(args, 3, "create <guild_id> <text|voice|category> <name> [position|parent_id]");
        String extra = args.length > 4 && !args[4].isBlank() ? args[4] : null;

        ChannelCreateRequest request = switch (kind) {
            case "text" -> {
                ChannelCreateRequest text = ChannelCreateRequest.text(name);
                if (extra != null) {
                    text.setParentId(extra);
                }
                yield text;
            }
            case "voice" -> ChannelCreateRequest.voice(name);
            case "category" -> ChannelCreateRequest.category(name,
                    Integer.parseInt(BotEnv.arg(args, 4, "create <guild_id> category <name> <position(>=2)>")));
            default -> throw new IllegalArgumentException("kind 只能是 text/voice/category，当前值: " + kind);
        };

        Channel created = client.channelManage().createChannel(guildId, request);
        log.info("已创建 {}", line(created));
        log.info("平台随后会推 CHANNEL_CREATE（需订阅 Intents.GUILDS，1<<0）");
    }

    /** 私密子频道：private_type=2 的成员清单只有创建接口能传，改不了，只能删了重建。 */
    private static void privateCreate(QQBotClient client, String[] args) {
        String guildId = BotEnv.arg(args, 1, "private-create <guild_id> <name> <user_id...>");
        String name = BotEnv.arg(args, 2, "private-create <guild_id> <name> <user_id...>");
        List<String> userIds = Arrays.asList(Arrays.copyOfRange(args, 3, args.length));
        if (userIds.isEmpty()) {
            throw new IllegalArgumentException("private_type=2 至少要一个成员，用法: " + USAGE);
        }

        Channel created = client.channelManage().createChannel(guildId,
                ChannelCreateRequest.text(name)
                        .setPrivateType(Channel.PRIVATE_TYPE_ASSIGN)
                        .setPrivateUserIds(userIds));
        log.info("已创建指定成员可见的子频道 {}，成员={}", created.getId(), userIds);
    }

    /**
     * 删除：DELETE 无响应体（204），SDK 返回 void。
     * 这里先查一次详情再删，是因为删除不可恢复，至少要让你看清删的是哪一条。
     */
    private static void delete(QQBotClient client, String channelId) {
        describe(client.channelManage().getChannel(channelId));
        client.channelManage().deleteChannel(channelId);
        log.info("已删除子频道 {}（不可恢复，平台会推 CHANNEL_DELETE）", channelId);
    }

    private static void describe(Channel channel) {
        log.info("子频道 {}", line(channel));
    }

    private static String line(Channel channel) {
        return String.format("id=%s 名称=%s 类型=%s(%s) 子类型=%s 排序=%s 所属分组=%s 私密=%s 发言权限=%s 权限串=%s",
                channel.getId(), channel.getName(), typeText(channel.getType()), channel.getType(),
                channel.getSubType(), channel.getPosition(), channel.getParentId(),
                privateText(channel.getPrivateType()), speakText(channel.getSpeakPermission()),
                channel.getPermissions());
    }

    /** type 是官方数字，打印时换成中文，避免对着 4 猜是分组还是别的。 */
    private static String typeText(Integer type) {
        if (type == null) {
            return "未知";
        }
        return switch (type) {
            case Channel.TYPE_TEXT -> "文字";
            case Channel.TYPE_VOICE -> "语音";
            case Channel.TYPE_CATEGORY -> "分组";
            case Channel.TYPE_LIVE -> "直播";
            case Channel.TYPE_APP -> "应用";
            case Channel.TYPE_FORUM -> "论坛";
            default -> "其它";
        };
    }

    private static String privateText(Integer privateType) {
        if (privateType == null) {
            return "未知";
        }
        return switch (privateType) {
            case Channel.PRIVATE_TYPE_PUBLIC -> "公开";
            case Channel.PRIVATE_TYPE_ADMIN -> "管理员可见";
            case Channel.PRIVATE_TYPE_ASSIGN -> "指定成员可见";
            default -> "其它(" + privateType + ")";
        };
    }

    private static String speakText(Integer speakPermission) {
        if (speakPermission == null) {
            return "未知";
        }
        return switch (speakPermission) {
            case Channel.SPEAK_PERMISSION_ALL -> "所有人";
            case Channel.SPEAK_PERMISSION_ADMIN_ASSIGN -> "管理员+指定成员";
            case Channel.SPEAK_PERMISSION_INVALID -> "无效";
            default -> "其它(" + speakPermission + ")";
        };
    }
}
