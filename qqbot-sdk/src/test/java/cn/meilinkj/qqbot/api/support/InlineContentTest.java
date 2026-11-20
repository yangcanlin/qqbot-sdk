package cn.meilinkj.qqbot.api.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 内嵌格式标签拼装测试，逐条对齐官方「文本交互」页面的标签写法与限制：
 * https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/trans/text-chain.html
 */
class InlineContentTest {

    @Test
    void atTagsUseLatestFormat() {
        assertEquals("<qqbot-at-user id=\"MEMBER_OPENID\" />", InlineContent.atUser("MEMBER_OPENID"));
        assertEquals("<qqbot-at-everyone />", InlineContent.atEveryone());
        assertThrows(NullPointerException.class, () -> InlineContent.atUser(null));
        assertThrows(IllegalArgumentException.class, () -> InlineContent.atUser(" "));
    }

    @Test
    void cmdTagsAreUrlEncodedWithinLengthLimit() {
        assertEquals("<qqbot-cmd-enter text=\"%E4%BD%A0%E5%A5%BD\" />", InlineContent.cmdEnter("你好"));

        assertEquals("<qqbot-cmd-input text=\"%E6%9F%A5%E8%AF%A2\" show=\"%E6%9F%A5%E8%AF%A2%E5%A4%A9%E6%B0%94\" reference=\"false\" />",
                InlineContent.cmdInput("查询", "查询天气", false));
        // show 选填，官方默认取 text 值
        assertEquals("<qqbot-cmd-input text=\"%E6%9F%A5%E8%AF%A2\" show=\"%E6%9F%A5%E8%AF%A2\" reference=\"false\" />",
                InlineContent.cmdInput("查询"));
        assertEquals("<qqbot-cmd-input text=\"help\" show=\"help\" reference=\"true\" />",
                InlineContent.cmdInput("help", null, true));

        assertThrows(IllegalArgumentException.class, () -> InlineContent.cmdEnter("1".repeat(101)));
        assertThrows(IllegalArgumentException.class, () -> InlineContent.cmdInput("1".repeat(101)));
    }

    @Test
    void channelAndEmojiTags() {
        assertEquals("<#100001>", InlineContent.channel("100001"));
        assertEquals("<emoji:1>", InlineContent.emoji("1"));
        assertThrows(NullPointerException.class, () -> InlineContent.channel(null));
        assertThrows(IllegalArgumentException.class, () -> InlineContent.emoji(""));
    }
}
