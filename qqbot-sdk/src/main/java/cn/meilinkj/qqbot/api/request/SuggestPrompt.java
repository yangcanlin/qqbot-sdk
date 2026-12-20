package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 自动建议（官方 schema {@code SuggestPrompt}），单条消息 {@code suggest_prompt} 数组的元素。
 *
 * <p>官方限制：一条消息最多 {@value #MAX_PER_MESSAGE} 条建议，每条建议最多 20 个汉字，内容不能为空。
 * 仅单聊接口支持：POST /v2/users/{user_openid}/messages（文本、Markdown）与
 * POST /v2/users/{user_openid}/stream_messages；官方发送群聊消息页未定义该字段。</p>
 *
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_users_user_openid_messages.post.html">发送单聊消息</a>
 */
public class SuggestPrompt {

    /** 官方：一条消息最多 3 条自动建议 */
    public static final int MAX_PER_MESSAGE = 3;

    /** 建议文本，点击后直接作为用户消息发送 */
    @JsonProperty("text")
    private String text;

    public SuggestPrompt() {
    }

    public SuggestPrompt(String text) {
        this.text = text;
    }

    public static SuggestPrompt of(String text) {
        return new SuggestPrompt(text);
    }

    /** 校验条数上限与建议文本非空，供请求体 setter 共用；超限的 err_code 官方未公布，不做长度校验。 */
    static void check(List<SuggestPrompt> prompts) {
        if (prompts == null) {
            return;
        }
        if (prompts.size() > MAX_PER_MESSAGE) {
            throw new IllegalArgumentException("官方单条消息最多 " + MAX_PER_MESSAGE + " 条自动建议，当前: " + prompts.size());
        }
        for (SuggestPrompt prompt : prompts) {
            if (prompt == null || prompt.getText() == null || prompt.getText().isBlank()) {
                throw new IllegalArgumentException("官方自动建议文本不能为空");
            }
        }
    }

    public String getText() {
        return text;
    }

    public SuggestPrompt setText(String text) {
        this.text = text;
        return this;
    }
}
