package cn.meilinkj.qqbot.core.event;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * 原始事件登记项：按官方事件名（Payload 外层 {@code t}）匹配，参数为原始事件体 {@code d}。
 * 未建模事件与"想直接看原始 JSON"的场景用它，默认排在处理器链最后。
 */
final class RawSubscription extends Subscription<BotEvent> implements Handler {

    /** 原始监听的默认顺序：晚于所有类型化处理器。 */
    static final int DEFAULT_ORDER = Integer.MAX_VALUE;

    private final String eventName;
    private final Consumer<JsonNode> consumer;

    RawSubscription(String id, String owner, int order, String eventName, Consumer<JsonNode> consumer) {
        super(id, owner, order, new Class<?>[]{BotEvent.class}, null);
        this.eventName = eventName;
        this.consumer = consumer;
    }

    String eventName() {
        return eventName;
    }

    @Override
    boolean matches(BotEvent event) {
        return eventName.equals(event.getEventType());
    }

    @Override
    public void invoke(BotEvent event, EventContext ctx) {
        consumer.accept(event.getRaw());
    }

    @Override
    String describeTargets() {
        return String.format(Locale.ROOT, "raw:%s", eventName);
    }
}
