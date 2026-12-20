package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.List;

/**
 * 流式发送单聊消息请求体（官方 POST /v2/users/{user_openid}/stream_messages）。
 *
 * <p>官方规则：每个分片使用相同 stream_msg_id（首片不传，由服务端返回），index 从 0 递增，
 * input_state=1 生成中、10 生成结束、11 自动建议生成中、20 消息发送完成；input_mode=replace 时
 * content_raw 为全量正文，且必须以已下发前缀开头（否则 err_code=40007）。</p>
 *
 * <p>自动建议（{@code suggest_prompt}，官方 2026-12-18 新增）只能携带在 input_state=20 的收尾分片上，
 * 官方原话：「如果需要发送自动建议,则发送完正文后,不能发送状态10。」</p>
 */
public class StreamMessageRequest {

    /** 增量拼接：content_raw 追加到已有内容 */
    public static final String INPUT_MODE_APPEND = "append";
    /** 全量替换：content_raw 为当前完整正文 */
    public static final String INPUT_MODE_REPLACE = "replace";

    /** 生成中 */
    public static final int INPUT_STATE_GENERATING = 1;
    /** 生成结束 */
    public static final int INPUT_STATE_FINISHED = 10;
    /** 自动建议生成中（官方 2026-12-18 起 input_state 新增该取值） */
    public static final int INPUT_STATE_SUGGEST_GENERATING = 11;
    /** 消息发送完成；自动建议只能挂在该状态的分片上 */
    public static final int INPUT_STATE_SENT = 20;

    public static final String CONTENT_TYPE_TEXT = "text";
    public static final String CONTENT_TYPE_MARKDOWN = "markdown";

    @JsonProperty("input_mode")
    private String inputMode;

    /** 输入状态：1=生成中，10=生成结束，11=自动建议生成中，20=消息发送完成 */
    @JsonProperty("input_state")
    private Integer inputState;

    /** 分片序号，从 0 递增 */
    @JsonProperty("index")
    private Integer index;

    @JsonProperty("content_type")
    private String contentType;

    @JsonProperty("content_raw")
    private String contentRaw;

    /** 被动回复事件 ID（与 msg_id 二选一） */
    @JsonProperty("event_id")
    private String eventId;

    /** 被动回复消息 ID（与 event_id 二选一） */
    @JsonProperty("msg_id")
    private String msgId;

    /** 流式消息 ID：首片由服务端返回，后续分片必须携带 */
    @JsonProperty("stream_msg_id")
    private String streamMsgId;

    @JsonProperty("msg_seq")
    private Integer msgSeq;

    /** true 时不校验 msg_id / event_id 有效期 */
    @JsonProperty("is_wakeup")
    private Boolean isWakeup;

    /** 自动建议：官方限制单条消息最多 3 条、每条最多 20 个汉字，且只在 input_state=20 的分片携带 */
    @JsonProperty("suggest_prompt")
    private List<SuggestPrompt> suggestPrompt;

    /** 首片（增量文本）：input_mode=append、index=0、生成中。 */
    public static StreamMessageRequest appendText(String msgId, String contentRaw) {
        return new StreamMessageRequest()
                .setMsgId(msgId)
                .setInputMode(INPUT_MODE_APPEND)
                .setContentType(CONTENT_TYPE_TEXT)
                .setContentRaw(contentRaw)
                .setIndex(0)
                .setInputState(INPUT_STATE_GENERATING);
    }

    /** 首片（全量 Markdown）：input_mode=replace、index=0、生成中。 */
    public static StreamMessageRequest replaceMarkdown(String msgId, String fullContent) {
        return new StreamMessageRequest()
                .setMsgId(msgId)
                .setInputMode(INPUT_MODE_REPLACE)
                .setContentType(CONTENT_TYPE_MARKDOWN)
                .setContentRaw(fullContent)
                .setIndex(0)
                .setInputState(INPUT_STATE_GENERATING);
    }

    /** 被动回复：用事件 ID（INTERACTION_CREATE 等场景）代替 msg_id。 */
    public StreamMessageRequest replyByEventId(String eventId) {
        return setEventId(eventId).setMsgId(null);
    }

    /** 标记为最后一片：input_state=10。 */
    public StreamMessageRequest finish() {
        return setInputState(INPUT_STATE_FINISHED);
    }

    /**
     * 收尾片并携带自动建议：input_state=20（消息发送完成）+ suggest_prompt。
     * 官方要求带自动建议时正文发完后不能再发 input_state=10。
     */
    public StreamMessageRequest finishWithSuggest(String... texts) {
        setInputState(INPUT_STATE_SENT);
        if (texts == null || texts.length == 0) {
            return setSuggestPrompt(null);
        }
        List<SuggestPrompt> prompts = new ArrayList<>(texts.length);
        for (String text : texts) {
            prompts.add(SuggestPrompt.of(text));
        }
        return setSuggestPrompt(prompts);
    }

    public String getInputMode() {
        return inputMode;
    }

    public StreamMessageRequest setInputMode(String inputMode) {
        if (inputMode != null && !INPUT_MODE_APPEND.equals(inputMode) && !INPUT_MODE_REPLACE.equals(inputMode)) {
            throw new IllegalArgumentException("官方 input_mode 仅支持 append / replace，当前: " + inputMode);
        }
        this.inputMode = inputMode;
        return this;
    }

    public Integer getInputState() {
        return inputState;
    }

    public StreamMessageRequest setInputState(Integer inputState) {
        if (inputState != null && inputState != INPUT_STATE_GENERATING && inputState != INPUT_STATE_FINISHED
                && inputState != INPUT_STATE_SUGGEST_GENERATING && inputState != INPUT_STATE_SENT) {
            throw new IllegalArgumentException("官方 input_state 仅支持 1（生成中）/ 10（生成结束）/ 11（自动建议生成中）/ 20（消息发送完成），当前: " + inputState);
        }
        this.inputState = inputState;
        return this;
    }

    public Integer getIndex() {
        return index;
    }

    public StreamMessageRequest setIndex(Integer index) {
        if (index != null && index < 0) {
            throw new IllegalArgumentException("官方 index 从 0 递增，不能为负数");
        }
        this.index = index;
        return this;
    }

    public String getContentType() {
        return contentType;
    }

    public StreamMessageRequest setContentType(String contentType) {
        this.contentType = contentType;
        return this;
    }

    public String getContentRaw() {
        return contentRaw;
    }

    public StreamMessageRequest setContentRaw(String contentRaw) {
        this.contentRaw = contentRaw;
        return this;
    }

    public String getEventId() {
        return eventId;
    }

    public StreamMessageRequest setEventId(String eventId) {
        this.eventId = eventId;
        return this;
    }

    public String getMsgId() {
        return msgId;
    }

    public StreamMessageRequest setMsgId(String msgId) {
        this.msgId = msgId;
        return this;
    }

    public String getStreamMsgId() {
        return streamMsgId;
    }

    public StreamMessageRequest setStreamMsgId(String streamMsgId) {
        this.streamMsgId = streamMsgId;
        return this;
    }

    public Integer getMsgSeq() {
        return msgSeq;
    }

    public StreamMessageRequest setMsgSeq(Integer msgSeq) {
        this.msgSeq = msgSeq;
        return this;
    }

    public Boolean getIsWakeup() {
        return isWakeup;
    }

    public StreamMessageRequest setIsWakeup(Boolean isWakeup) {
        this.isWakeup = isWakeup;
        return this;
    }

    public List<SuggestPrompt> getSuggestPrompt() {
        return suggestPrompt;
    }

    public StreamMessageRequest setSuggestPrompt(List<SuggestPrompt> suggestPrompt) {
        SuggestPrompt.check(suggestPrompt);
        this.suggestPrompt = suggestPrompt;
        return this;
    }
}
