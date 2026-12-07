package cn.meilinkj.qqbot.core.util;

import cn.meilinkj.qqbot.core.exception.QQBotException;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Jackson 3 JSON 工具。官方接口字段均为 snake_case，实体类通过 {@code @JsonProperty} 显式映射。
 *
 * <p>Jackson 3 的 core / databind 包名为 {@code tools.jackson.*}，但注解仍复用 Jackson 2 的
 * {@code com.fasterxml.jackson.annotation}，两套 Jackson 可按包名共存。</p>
 */
public final class JsonUtil {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            // Jackson 3 把该默认值翻转成了 true：网关帧缺 op 这类基本类型字段时会直接抛异常，
            // 这里保持 2.x 的容忍语义（官方载荷字段可缺省）
            .configure(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, false)
            .changeDefaultPropertyInclusion(incl -> JsonInclude.Value.ALL_NON_NULL)
            .build();

    private JsonUtil() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new QQBotException("JSON 序列化失败", e);
        }
    }

    public static <T> T fromJson(String json, Class<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (JacksonException e) {
            throw new QQBotException("JSON 反序列化失败: " + type.getSimpleName(), e);
        }
    }

    public static <T> T fromJson(JsonNode node, Class<T> type) {
        try {
            return MAPPER.treeToValue(node, type);
        } catch (JacksonException e) {
            throw new QQBotException("JSON 反序列化失败: " + type.getSimpleName(), e);
        }
    }

    public static JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (JacksonException e) {
            throw new QQBotException("JSON 解析失败", e);
        }
    }
}
