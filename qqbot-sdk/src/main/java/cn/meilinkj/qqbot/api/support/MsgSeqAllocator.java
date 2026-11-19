package cn.meilinkj.qqbot.api.support;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 被动回复 msg_seq 分配器：同一 msg_id 多次回复时序号自动递增，避免平台去重导致发送失败。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages.post.html">发送群聊消息-msg_seq</a>
 */
public class MsgSeqAllocator {

    /** 序号缓存上限：按最近最少使用淘汰，避免长期运行的机器人无限增长。 */
    private static final int MAX_ENTRIES = 10_000;

    private final Map<String, AtomicInteger> seqMap = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, AtomicInteger> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    /** 返回该 msg_id 的下一个可用序号（首次为 1）。 */
    public synchronized int next(String msgId) {
        return seqMap.computeIfAbsent(msgId, key -> new AtomicInteger()).incrementAndGet();
    }
}