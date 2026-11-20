package cn.meilinkj.qqbot.example.manage;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.api.request.BlacklistUserRequest;
import cn.meilinkj.qqbot.api.request.JoinApprovalOpRequest;
import cn.meilinkj.qqbot.api.request.MuteSettingRequest;
import cn.meilinkj.qqbot.api.response.GroupInfo;
import cn.meilinkj.qqbot.api.response.GroupMember;
import cn.meilinkj.qqbot.api.response.JoinRequest;
import cn.meilinkj.qqbot.api.response.MuteSetting;
import cn.meilinkj.qqbot.api.response.Page;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.exception.ApiException;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 【群管理】一条命令一个子操作：群信息、成员翻页、禁言、黑名单、入群申请审批。
 *
 * <p>权限提示（真机踩过，别当 SDK 的 bug）：</p>
 * <ul>
 *   <li>群基本信息 {@code GET /v2/groups/{id}/info} 白名单开放，未开通返回 err_code=11253；</li>
 *   <li>禁言、批量移除、入群申请审批这类接口要求<b>机器人在该群是管理员/群主</b>，
 *       否则返回 err_code=40011030；</li>
 *   <li>单次批量上限：移除与黑名单操作 ≤20 人，禁言 ≤20 人，入群申请单页 ≤50 条。</li>
 * </ul>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.manage.GroupManageSamples \
 *   -Dexec.args="群ID info"
 *
 * # 其他子命令
 *   -Dexec.args="群ID members"                          # 自动翻页拉全部成员
 *   -Dexec.args="群ID mute 成员ID 10"                   # 禁言 10 分钟
 *   -Dexec.args="群ID unmute 成员ID"                    # 解除禁言
 *   -Dexec.args="群ID blacklist"                        # 查黑名单
 *   -Dexec.args="群ID join-requests"                    # 拉入群申请
 *   -Dexec.args="群ID approve 成员ID 申请ID"             # 通过
 *   -Dexec.args="群ID decline 成员ID 申请ID"             # 拒绝并拉黑
 * </pre>
 */
public final class GroupManageSamples {

    private static final Logger log = LoggerFactory.getLogger(GroupManageSamples.class);

    private GroupManageSamples() {
    }

    public static void main(String[] args) {
        String groupOpenid = BotEnv.arg(args, 0, "GroupManageSamples <group_openid> <command> [参数...]");
        String command = args.length > 1 ? args[1] : "info";
        QQBotConfig config = BotEnv.config("main");

        try (QQBotClient client = new QQBotClient(config)) {
            switch (command) {
                case "info" -> info(client, groupOpenid);
                case "members" -> members(client, groupOpenid);
                case "mute" -> mute(client, groupOpenid, require(args, 2, "成员ID"),
                        Long.parseLong(require(args, 3, "禁言分钟数")));
                case "unmute" -> client.groupManage().setGroupMute(groupOpenid,
                        MuteSettingRequest.unmute(require(args, 2, "成员ID")));
                case "blacklist" -> blacklist(client, groupOpenid);
                case "mute-setting" -> {
                    MuteSetting setting = client.groupManage().getMuteSetting(groupOpenid);
                    log.info("全局禁言模式={} 成员规则={}", setting.getGlobalRule() == null ? null
                            : setting.getGlobalRule().getMode(), setting.getMembers());
                }
                case "join-requests" -> joinRequests(client, groupOpenid);
                case "approve" -> client.groupManage().approveJoinRequest(groupOpenid,
                        require(args, 2, "成员ID"),
                        JoinApprovalOpRequest.approve(require(args, 3, "join_request_id")));
                case "decline" -> client.groupManage().approveJoinRequest(groupOpenid,
                        require(args, 2, "成员ID"),
                        JoinApprovalOpRequest.decline(require(args, 3, "join_request_id"), "不符合入群条件", true));
                default -> log.warn("未知子命令：{}", command);
            }
        } catch (ApiException e) {
            log.error("接口失败 http={} errCode={} message={} traceId={} body={}",
                    e.getHttpStatus(), e.getErrCode(), e.getMessage(), e.getTraceId(), e.getRawBody());
        }
    }

    /** 群基本信息：机器人名下群才查得到，白名单未开通会抛 err_code=11253。 */
    private static void info(QQBotClient client, String groupOpenid) {
        GroupInfo info = client.groupManage().getGroupInfo(groupOpenid);
        log.info("群名称={} 群介绍={} 群等级={} 成员数={} 标签={}",
                info.getGroupName(), info.getGroupFingerMemo(), info.getGroupClassText(),
                info.getGroupMemberNum(), info.getGroupTags());
    }

    /** 成员列表是 cursor 翻页：nextCursor 为空即到底，SDK 用 Page 把两样一起返回。 */
    private static void members(QQBotClient client, String groupOpenid) {
        int total = 0;
        String cursor = null;
        do {
            Page<GroupMember> page = client.groupManage().getGroupMembers(groupOpenid, cursor);
            for (GroupMember member : page.getItems()) {
                total++;
                log.info("  [{}] {} role={} bot={} 入群时间={}", total, member.getUsername(),
                        member.getMemberRole(), member.isBot(), member.getJoinedAt());
            }
            cursor = page.getNextCursor();
        } while (cursor != null && !cursor.isEmpty());
        log.info("共拉取 {} 名成员", total);
    }

    /**
     * 禁言：官方 {@code mute_expire_at} 是 RFC3339 的"到期时刻"而不是时长，
     * 所以这里由分钟数换算成到期时间戳；最长 30 天。
     */
    private static void mute(QQBotClient client, String groupOpenid, String memberOpenid, long minutes) {
        OffsetDateTime expireAt = OffsetDateTime.now(ZoneOffset.ofHours(8)).plusMinutes(minutes);
        String rfc3339 = expireAt.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        client.groupManage().setGroupMute(groupOpenid, MuteSettingRequest.muteTo(memberOpenid, rfc3339));
        log.info("已禁言 {} 至 {}", memberOpenid, rfc3339);
    }

    /** 黑名单：查询用 cursor 翻页，添加/删除一次最多 20 人。 */
    private static void blacklist(QQBotClient client, String groupOpenid) {
        Page<?> page = client.groupManage().getBlacklistMembers(groupOpenid, null, 20);
        log.info("黑名单 {} 条，下一页 cursor={}", page.getItems().size(), page.getNextCursor());
        List<String> toAdd = List.of("示例成员openid");
        log.info("添加黑名单结果（演示，openid 请换成真实值）：{}",
                client.groupManage().operateBlacklist(groupOpenid, BlacklistUserRequest.add(toAdd)));
    }

    /** 入群申请：需群管理员身份；审批要带申请列表里的 join_request_id。 */
    private static void joinRequests(QQBotClient client, String groupOpenid) {
        Page<JoinRequest> page = client.groupManage().getJoinRequests(groupOpenid, null, 20);
        for (JoinRequest request : page.getItems()) {
            log.info("申请 joinRequestId={} 用户={} 来源={} 申请时间={} 风险提示={}",
                    request.getJoinRequestId(), request.getUsername(), request.getApplySource(),
                    request.getApplyAt(), request.getRiskTips());
        }
        if (page.hasNext()) {
            log.info("还有下一页，cursor={}", page.getNextCursor());
        }
    }

    private static String require(String[] args, int index, String name) {
        if (args.length <= index || args[index].isBlank()) {
            throw new IllegalArgumentException("缺少参数：" + name + "（第 " + (index + 1) + " 个命令行参数）");
        }
        return args[index];
    }
}
