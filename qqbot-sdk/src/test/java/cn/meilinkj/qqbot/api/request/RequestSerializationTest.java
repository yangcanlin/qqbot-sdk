package cn.meilinkj.qqbot.api.request;

import tools.jackson.databind.JsonNode;
import cn.meilinkj.qqbot.api.support.MsgSeqAllocator;
import cn.meilinkj.qqbot.core.util.JsonUtil;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 请求体序列化测试，字段名与结构对齐官方发送消息接口文档：
 * https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages.post.html
 */
class RequestSerializationTest {

    @Test
    void textMessageWithPassiveReply() {
        MessageRequest req = MessageRequest.text("hello").replyTo("MSG1", 2);
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(req));
        assertEquals(0, json.get("msg_type").asInt());
        assertEquals("hello", json.get("content").asText());
        assertEquals("MSG1", json.get("msg_id").asText());
        assertEquals(2, json.get("msg_seq").asInt());
        assertFalse(json.has("markdown"));
        assertFalse(json.has("media"));
    }

    @Test
    void mediaMessage() {
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(MessageRequest.media("FILE_INFO")));
        assertEquals(7, json.get("msg_type").asInt());
        assertEquals("FILE_INFO", json.get("media").get("file_info").asText());
    }

    @Test
    void markdownMessage() {
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(
                MessageRequest.markdown(MessageMarkdown.ofContent("# title"))));
        assertEquals(2, json.get("msg_type").asInt());
        assertEquals("# title", json.get("markdown").get("content").asText());
    }

    @Test
    void markdownCustomTemplateParams() {
        MessageMarkdown markdown = new MessageMarkdown()
                .setCustomTemplateId("TPL1")
                .setParams(List.of(new MessageMarkdown.Param("title", List.of("标题")),
                        new MessageMarkdown.Param("list", List.of("a", "b"))))
                .setForceVerifyImageResource(true);
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(MessageRequest.markdown(markdown)));
        JsonNode md = json.get("markdown");
        assertEquals("TPL1", md.get("custom_template_id").asText());
        assertTrue(md.get("force_verify_image_resource").asBoolean());
        assertEquals("title", md.get("params").get(0).get("key").asText());
        assertEquals("标题", md.get("params").get(0).get("values").get(0).asText());
        assertEquals(2, md.get("params").get(1).get("values").size());
        // 原生 content 与模板字段互斥，未设置时不序列化
        assertFalse(md.has("content"));
    }

    @Test
    void cardMessage() {
        MessageCard card = MessageCard.tuwen("标题", "描述", "https://example.com", "https://example.com/a.png");
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(MessageRequest.card(card)));
        assertEquals(8, json.get("msg_type").asInt());
        assertEquals("tuwen", json.get("card").get("type").asText());
        assertEquals("标题", json.get("card").get("content").get("title").asText());
    }

    @Test
    void keyboardStructureMatchesOfficialSchema() {
        Keyboard.Button button = new Keyboard.Button()
                .setId("btn1")
                .setRenderData(new Keyboard.RenderData().setLabel("点赞").setVisitedLabel("已赞").setStyle(1))
                .setAction(new Keyboard.Action()
                        .setType(1)
                        .setData("like")
                        .setPermission(Keyboard.Permission.all())
                        .setUnsupportTips("请升级版本"));
        Keyboard keyboard = Keyboard.ofRows(List.of(Keyboard.Row.of(button)));
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(keyboard));

        JsonNode btn = json.get("content").get("rows").get(0).get("buttons").get(0);
        assertEquals("btn1", btn.get("id").asText());
        assertEquals("点赞", btn.get("render_data").get("label").asText());
        assertEquals("已赞", btn.get("render_data").get("visited_label").asText());
        assertEquals(1, btn.get("action").get("type").asInt());
        assertEquals("like", btn.get("action").get("data").asText());
        assertEquals(2, btn.get("action").get("permission").get("type").asInt());
        assertEquals("请升级版本", btn.get("action").get("unsupport_tips").asText());
    }

    @Test
    void inputNotifyValidation() {
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(InputNotify.typing(30)));
        assertEquals(1, json.get("input_type").asInt());
        assertEquals(30, json.get("input_second").asInt());
        assertThrows(IllegalArgumentException.class, () -> InputNotify.typing(0));
        assertThrows(IllegalArgumentException.class, () -> InputNotify.typing(61));
    }

    @Test
    void uploadPrepareUsesStringSizes() {
        UploadPrepareRequest req = new UploadPrepareRequest(2, 123456789L, "v.mp4", "MD5", "SHA1", "MD510M");
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(req));
        assertEquals(2, json.get("file_type").asInt());
        assertTrue(json.get("file_size").isTextual());
        assertEquals("123456789", json.get("file_size").asText());
        assertEquals("MD510M", json.get("md5_10m").asText());
    }

    @Test
    void uploadPartFinishUsesStringBlockSize() {
        UploadPartFinishRequest req = new UploadPartFinishRequest("UP1", 0, 1024, "MD5");
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(req));
        assertEquals("UP1", json.get("upload_id").asText());
        assertEquals(0, json.get("part_index").asInt());
        assertTrue(json.get("block_size").isTextual());
        assertEquals("1024", json.get("block_size").asText());
    }

    /** 官方 2026-12-18：suggest_prompt 是请求体顶层数组，元素只有 text 字段。 */
    @Test
    void suggestPromptOnMessageRequest() {
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(
                MessageRequest.markdown(MessageMarkdown.ofContent("# 结果")).suggestPrompt("继续", "换一个")));
        JsonNode prompts = json.get("suggest_prompt");
        assertTrue(prompts.isArray());
        assertEquals(2, prompts.size());
        assertEquals("继续", prompts.get(0).get("text").asText());
        assertEquals(1, prompts.get(0).size());
        assertFalse(JsonUtil.tree(JsonUtil.toJson(MessageRequest.text("hi"))).has("suggest_prompt"));

        assertThrows(IllegalArgumentException.class, () ->
                MessageRequest.text("hi").suggestPrompt("1", "2", "3", "4"));
        assertThrows(IllegalArgumentException.class, () -> MessageRequest.text("hi").suggestPrompt(" "));
    }

    /** 官方：自动建议只能挂在 input_state=20 的流式收尾分片上。 */
    @Test
    void suggestPromptOnStreamRequestSentState() {
        JsonNode json = JsonUtil.tree(JsonUtil.toJson(StreamMessageRequest.replaceMarkdown("MSG1", "正文")
                .setStreamMsgId("S1").setIndex(1).finishWithSuggest("讲个笑话")));
        assertEquals(20, json.get("input_state").asInt());
        assertEquals("讲个笑话", json.get("suggest_prompt").get(0).get("text").asText());

        JsonNode bare = JsonUtil.tree(JsonUtil.toJson(StreamMessageRequest.replaceMarkdown("MSG1", "正文")
                .setStreamMsgId("S1").setIndex(1).finishWithSuggest()));
        assertEquals(20, bare.get("input_state").asInt());
        assertFalse(bare.has("suggest_prompt"));

        assertEquals(11, new StreamMessageRequest()
                .setInputState(StreamMessageRequest.INPUT_STATE_SUGGEST_GENERATING).getInputState());
        assertThrows(IllegalArgumentException.class, () -> new StreamMessageRequest().setInputState(21));
        assertThrows(IllegalArgumentException.class, () -> StreamMessageRequest.replaceMarkdown("M", "x")
                .setSuggestPrompt(List.of(new SuggestPrompt("a"), new SuggestPrompt("b"),
                        new SuggestPrompt("c"), new SuggestPrompt("d"))));
    }

    @Test
    void msgSeqAllocatorIncrementsPerMsgId() {
        MsgSeqAllocator allocator = new MsgSeqAllocator();
        assertEquals(1, allocator.next("M1"));
        assertEquals(2, allocator.next("M1"));
        assertEquals(1, allocator.next("M2"));
        assertEquals(3, allocator.next("M1"));
    }
}