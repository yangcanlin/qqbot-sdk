package cn.meilinkj.qqbot.api.support;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * 文本交互与内嵌格式拼装，对齐官方「消息交互/文本交互」的最新标签写法。
 * 旧协议 {@code <@userid>}、{@code @everyone} 官方已标注即将弃用，本类只生成新格式。
 * 内嵌格式仅在 {@code content} 中生效，Ark 和 Embed 中不生效。
 *
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/trans/text-chain.html">文本交互</a>
 * 与 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/message/format.html">内嵌格式</a>
 */
public final class InlineContent {

    /** 官方限制：指令文本 text/show 最大 100 字符 */
    public static final int CMD_TEXT_LIMIT = 100;

    private InlineContent() {
    }

    /**
     * @用户标签：{@code <qqbot-at-user id="" />}。
     * 群聊 markdown 消息的 id 填被 @ 群成员的 {@code member_openid}；文字子频道填 {@code user_openid}。
     */
    public static String atUser(String id) {
        return "<qqbot-at-user id=\"" + requireNotBlank(id, "id") + "\" />";
    }

    /**
     * @全部成员标签：{@code <qqbot-at-everyone />}。
     * 群聊需机器人为该群管理员，且每个群每个自然日仅可发送 1 次；文字子频道需具备发送 @全部成员 的权限。
     */
    public static String atEveryone() {
        return "<qqbot-at-everyone />";
    }

    /**
     * 回车指令（点击后文本直接发送）：{@code <qqbot-cmd-enter text="xxx" />}，官方要求 text 需 urlencode。
     * 仅 markdown 消息支持，群聊和文字子频道不支持该能力。
     */
    public static String cmdEnter(String text) {
        return "<qqbot-cmd-enter text=\"" + urlEncode(limit(text)) + "\" />";
    }

    /**
     * 参数指令（点击后文本插入输入框）：{@code <qqbot-cmd-input text="xxx" show="xxx" reference="false" />}。
     *
     * @param show      消息内展示的文本，选填，留空则取 text 值
     * @param reference 插入输入框时是否带消息原文回复引用
     */
    public static String cmdInput(String text, String show, boolean reference) {
        String shown = show == null || show.isEmpty() ? text : show;
        return "<qqbot-cmd-input text=\"" + urlEncode(limit(text))
                + "\" show=\"" + urlEncode(limit(shown)) + "\" reference=\"" + reference + "\" />";
    }

    /** 参数指令默认形态：展示文本与发送文本一致，且不带原文引用。 */
    public static String cmdInput(String text) {
        return cmdInput(text, null, false);
    }

    /** 跳转子频道标签：{@code <#channel_id>}，仅频道可用且只支持当前频道内的子频道。 */
    public static String channel(String channelId) {
        return "<#" + requireNotBlank(channelId, "channelId") + ">";
    }

    /** 系统表情标签：{@code <emoji:id>}，仅频道可用且仅支持 type=1 的系统表情。 */
    public static String emoji(String emojiId) {
        return "<emoji:" + requireNotBlank(emojiId, "emojiId") + ">";
    }

    private static String limit(String value) {
        String text = requireNotBlank(value, "text");
        if (text.length() > CMD_TEXT_LIMIT) {
            throw new IllegalArgumentException("指令文本超过官方 " + CMD_TEXT_LIMIT + " 字符上限");
        }
        return text;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
