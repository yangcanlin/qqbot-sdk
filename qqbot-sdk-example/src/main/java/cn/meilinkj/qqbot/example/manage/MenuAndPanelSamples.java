package cn.meilinkj.qqbot.example.manage;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.api.request.Menu;
import cn.meilinkj.qqbot.api.request.MenuItem;
import cn.meilinkj.qqbot.api.request.Panel;
import cn.meilinkj.qqbot.api.request.PanelCreateRequest;
import cn.meilinkj.qqbot.api.request.PanelItem;
import cn.meilinkj.qqbot.api.request.PanelTargetRequest;
import cn.meilinkj.qqbot.api.request.SubMenuItem;
import cn.meilinkj.qqbot.api.response.BotInfo;
import cn.meilinkj.qqbot.api.response.GroupBotState;
import cn.meilinkj.qqbot.api.response.MenuResponse;
import cn.meilinkj.qqbot.api.response.PanelRecord;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.example.support.BotEnv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 【菜单与面板】机器人自身配置类接口：机器人信息、群内状态、分享链接、全局自定义菜单、指令面板。
 *
 * <p>两者作用范围不同，别配错地方：</p>
 * <ul>
 *   <li>自定义菜单（{@code /v2/menu}）只作用于<b>单聊</b>，全量覆盖、对所有用户生效，最多 10 项；</li>
 *   <li>指令面板（{@code /v2/panels}）按 scope 区分 c2c/group/channel/dm，可再绑定到指定用户或群，
 *       一个机器人最多 20 个面板。面板里 type=command 的点击只把名称填进输入框，不会触发互动事件。</li>
 * </ul>
 *
 * <pre>
 * export QQBOT_MAIN_APP_ID=你的AppID
 * export QQBOT_MAIN_APP_SECRET=你的AppSecret
 * mvn -o -pl qqbot-sdk-example exec:java \
 *   -Dexec.mainClass=cn.meilinkj.qqbot.example.manage.MenuAndPanelSamples \
 *   -Dexec.args="群ID panel-list"
 *
 * # 子命令：bot / state / share-link / menu-get / menu-put
 * #         panel-list / panel-create / panel-delete 面板ID
 * </pre>
 */
public final class MenuAndPanelSamples {

    private static final Logger log = LoggerFactory.getLogger(MenuAndPanelSamples.class);

    private MenuAndPanelSamples() {
    }

    public static void main(String[] args) {
        String groupOpenid = args.length > 0 ? args[0] : null;
        String command = args.length > 1 ? args[1] : "bot";
        QQBotConfig config = BotEnv.config("main");

        try (QQBotClient client = new QQBotClient(config)) {
            switch (command) {
                case "bot" -> {
                    BotInfo bot = client.bot().getBot();
                    log.info("机器人 id={} 昵称={} 头像={} 欢迎语={} 分享链接={}",
                            bot.getId(), bot.getUsername(), bot.getAvatar(), bot.getWelcomeMsg(), bot.getShareUrl());
                }
                case "state" -> {
                    GroupBotState state = client.bot().getGroupBotState(need(groupOpenid));
                    log.info("群内状态：member_openid={} 入群时间={} 群内身份={} 接收消息设置={}",
                            state.getMemberOpenid(), state.getJoinedAt(), state.getMemberRole(),
                            state.getRecvMsgSetting());
                }
                case "share-link" -> log.info("分享链接：{}",
                        client.bot().generateShareLink("from=example").getUrl());
                case "menu-get" -> {
                    MenuResponse menu = client.menu().getMenu();
                    log.info("菜单 version={} items={}", menu.getVersion(),
                            menu.getMenu() == null ? "未设置过" : menu.getMenu().getItems());
                }
                case "menu-put" -> {
                    // PUT 是全量覆盖：每次都要提交完整菜单，改一项也要把其余项一起带上
                    Menu menu = Menu.of(
                            MenuItem.sendMessage("签到", "签到"),
                            MenuItem.submenu("帮助",
                                    SubMenuItem.sendMessage("指令一览", "帮助"),
                                    SubMenuItem.link("开发者文档", "https://bot.q.qq.com/wiki/")),
                            MenuItem.link("官网", "https://www.meilinkj.cn"),
                            MenuItem.toggle("接收群消息", "recv_group_msg", true));
                    log.info("菜单已覆盖，新 version={}", client.menu().setMenu(menu).getVersion());
                }
                case "panel-list" -> {
                    var page = client.panel().getPanels("group", null, 20);
                    for (PanelRecord record : page.getItems()) {
                        log.info("面板 id={} scope={} 目标类型={} version={} 更新时间={}",
                                record.getPanelId(), record.getScope(), record.getTargetType(),
                                record.getVersion(), record.getUpdatedAt());
                    }
                    log.info("下一页 cursor={}（空串表示到底）", page.getNextCursor());
                }
                case "panel-create" -> {
                    Panel panel = Panel.of(
                            PanelItem.command("签到", "每日签到领积分"),
                            PanelItem.command("排名", "查看签到排名"),
                            PanelItem.link("活动页", "https://www.meilinkj.cn"));
                    String panelId = client.panel().createPanel(
                            PanelCreateRequest.global(PanelCreateRequest.SCOPE_GROUP, panel));
                    log.info("已创建全局群面板 panel_id={}（要只对某些群生效再执行 target-add）", panelId);
                }
                case "target-add" -> {
                    String panelId = need(args.length > 2 ? args[2] : null);
                    client.panel().updatePanelTarget(panelId,
                            PanelTargetRequest.addGroups(need(groupOpenid)));
                    log.info("面板 {} 已关联群 {}", panelId, groupOpenid);
                }
                case "panel-delete" -> {
                    client.panel().deletePanel(need(args.length > 2 ? args[2] : null));
                    log.info("面板已删除");
                }
                default -> log.warn("未知子命令：{}", command);
            }
        }
    }

    private static String need(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("该子命令需要一个参数（群ID 或 panel_id）");
        }
        return value;
    }
}
