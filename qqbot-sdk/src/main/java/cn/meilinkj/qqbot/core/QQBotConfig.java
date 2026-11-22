package cn.meilinkj.qqbot.core;

import cn.meilinkj.qqbot.core.gateway.Intents;

import java.util.Objects;

/**
 * SDK 全局配置。
 *
 * <p>默认接口域名与鉴权方式对齐官方文档
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/interface-framework/api-use.html">接口调用与鉴权</a>：
 * 统一地址 {@code https://api.bot.qq.com}，请求头 {@code Authorization: QQBot {ACCESS_TOKEN}}。</p>
 */
public final class QQBotConfig {

    private final String appId;
    private final String appSecret;
    private final String baseUrl;
    private final long intents;
    private final int[] shard;
    private final int maxRetries;
    private final long retryBaseDelayMs;
    private final long retryMaxDelayMs;
    private final int requestsPerSecond;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final int writeTimeoutMs;
    private final long reconnectBaseDelayMs;
    private final long reconnectMaxDelayMs;
    private final int reconnectSameErrorLimit;
    private final int eventThreads;
    private final int eventQueueCapacity;
    private final long decisionTimeoutMs;
    private final boolean dedupeEnabled;
    private final int dedupeMaxEntries;
    private final long dedupeTtlMs;

    private QQBotConfig(Builder b) {
        this.appId = b.appId;
        this.appSecret = b.appSecret;
        this.baseUrl = b.baseUrl;
        this.intents = b.intents;
        this.shard = b.shard;
        this.maxRetries = b.maxRetries;
        this.retryBaseDelayMs = b.retryBaseDelayMs;
        this.retryMaxDelayMs = b.retryMaxDelayMs;
        this.requestsPerSecond = b.requestsPerSecond;
        this.connectTimeoutMs = b.connectTimeoutMs;
        this.readTimeoutMs = b.readTimeoutMs;
        this.writeTimeoutMs = b.writeTimeoutMs;
        this.reconnectBaseDelayMs = b.reconnectBaseDelayMs;
        this.reconnectMaxDelayMs = b.reconnectMaxDelayMs;
        this.reconnectSameErrorLimit = b.reconnectSameErrorLimit;
        this.eventThreads = b.eventThreads;
        this.eventQueueCapacity = b.eventQueueCapacity;
        this.decisionTimeoutMs = b.decisionTimeoutMs;
        this.dedupeEnabled = b.dedupeEnabled;
        this.dedupeMaxEntries = b.dedupeMaxEntries;
        this.dedupeTtlMs = b.dedupeTtlMs;
    }

    public static Builder builder(String appId, String appSecret) {
        return new Builder(appId, appSecret);
    }

    public String getAppId() {
        return appId;
    }

    public String getAppSecret() {
        return appSecret;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public long getIntents() {
        return intents;
    }

    public int[] getShard() {
        return shard.clone();
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public long getRetryBaseDelayMs() {
        return retryBaseDelayMs;
    }

    public long getRetryMaxDelayMs() {
        return retryMaxDelayMs;
    }

    public int getRequestsPerSecond() {
        return requestsPerSecond;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public int getWriteTimeoutMs() {
        return writeTimeoutMs;
    }

    public long getReconnectBaseDelayMs() {
        return reconnectBaseDelayMs;
    }

    public long getReconnectMaxDelayMs() {
        return reconnectMaxDelayMs;
    }

    /** 同一业务错误码/WS 关闭码连续失败达到该次数后熔断停连（0 表示关闭熔断）。 */
    public int getReconnectSameErrorLimit() {
        return reconnectSameErrorLimit;
    }

    /** 事件分区通道数（每台机器人独立）：同一分区内事件严格串行，不同分区并行。 */
    public int getEventThreads() {
        return eventThreads;
    }

    /** 单个事件分区通道的队列容量，队列满时新事件被丢弃并计数告警。 */
    public int getEventQueueCapacity() {
        return eventQueueCapacity;
    }

    /** 拦截器待决判定（{@code Decision.pending}）的最长等待时间。 */
    public long getDecisionTimeoutMs() {
        return decisionTimeoutMs;
    }

    /** 是否启用内置重复事件去重（拦截链 0 号位），默认关闭。 */
    public boolean isDedupeEnabled() {
        return dedupeEnabled;
    }

    /** 去重记录条数上限，超出按最近最少淘汰。 */
    public int getDedupeMaxEntries() {
        return dedupeMaxEntries;
    }

    /** 去重记录存活时间，默认 5 分钟：覆盖网关 Resume 补发造成重复投递的时间窗，与被动回复时效无关。 */
    public long getDedupeTtlMs() {
        return dedupeTtlMs;
    }

    /** 配置值相等判断：动态配置同步据此决定是否重建实例。 */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof QQBotConfig other)) {
            return false;
        }
        return intents == other.intents
                && maxRetries == other.maxRetries
                && retryBaseDelayMs == other.retryBaseDelayMs
                && retryMaxDelayMs == other.retryMaxDelayMs
                && requestsPerSecond == other.requestsPerSecond
                && connectTimeoutMs == other.connectTimeoutMs
                && readTimeoutMs == other.readTimeoutMs
                && writeTimeoutMs == other.writeTimeoutMs
                && reconnectBaseDelayMs == other.reconnectBaseDelayMs
                && reconnectMaxDelayMs == other.reconnectMaxDelayMs
                && reconnectSameErrorLimit == other.reconnectSameErrorLimit
                && eventThreads == other.eventThreads
                && eventQueueCapacity == other.eventQueueCapacity
                && decisionTimeoutMs == other.decisionTimeoutMs
                && dedupeEnabled == other.dedupeEnabled
                && dedupeMaxEntries == other.dedupeMaxEntries
                && dedupeTtlMs == other.dedupeTtlMs
                && appId.equals(other.appId)
                && appSecret.equals(other.appSecret)
                && baseUrl.equals(other.baseUrl)
                && java.util.Arrays.equals(shard, other.shard);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(appId, appSecret, baseUrl, intents, maxRetries, retryBaseDelayMs,
                retryMaxDelayMs, requestsPerSecond, connectTimeoutMs, readTimeoutMs, writeTimeoutMs,
                reconnectBaseDelayMs, reconnectMaxDelayMs, reconnectSameErrorLimit, eventThreads,
                eventQueueCapacity, decisionTimeoutMs, dedupeEnabled, dedupeMaxEntries, dedupeTtlMs);
        return 31 * result + java.util.Arrays.hashCode(shard);
    }

    @Override
    public String toString() {
        return "QQBotConfig[appId=" + appId + ", baseUrl=" + baseUrl + ", intents=" + intents
                + ", shard=" + java.util.Arrays.toString(shard) + ", eventThreads=" + eventThreads
                + ", dedupe=" + dedupeEnabled + "]";
    }

    public static final class Builder {
        private final String appId;
        private final String appSecret;
        private String baseUrl = "https://api.bot.qq.com";
        private long intents = Intents.GROUP_AND_C2C_EVENT.getValue();
        private int[] shard = {0, 1};
        private int maxRetries = 3;
        private long retryBaseDelayMs = 500;
        private long retryMaxDelayMs = 30_000;
        private int requestsPerSecond = 20;
        private int connectTimeoutMs = 10_000;
        private int readTimeoutMs = 15_000;
        private int writeTimeoutMs = 15_000;
        private long reconnectBaseDelayMs = 1_000;
        private long reconnectMaxDelayMs = 60_000;
        private int reconnectSameErrorLimit = 5;
        private int eventThreads = 4;
        private int eventQueueCapacity = 512;
        private long decisionTimeoutMs = 2_000;
        private boolean dedupeEnabled = false;
        private int dedupeMaxEntries = 4_096;
        private long dedupeTtlMs = 300_000;

        private Builder(String appId, String appSecret) {
            this.appId = Objects.requireNonNull(appId, "appId 不能为空");
            this.appSecret = Objects.requireNonNull(appSecret, "appSecret 不能为空");
            if (appId.isBlank() || appSecret.isBlank()) {
                throw new IllegalArgumentException("appId/appSecret 不能为空字符串");
            }
        }

        /** 接口域名，默认 https://api.bot.qq.com（官方统一地址）。 */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = Objects.requireNonNull(baseUrl);
            return this;
        }

        /** 订阅事件掩码，可用 {@link Intents#of(Intents...)} 组合。 */
        public Builder intents(long intents) {
            this.intents = intents;
            return this;
        }

        /** 分片 [shard_id, num_shards]，规则见官方文档 Shard 机制。 */
        public Builder shard(int shardId, int numShards) {
            if (shardId < 0 || numShards <= 0 || shardId >= numShards) {
                throw new IllegalArgumentException("非法 shard: [" + shardId + "," + numShards + "]");
            }
            this.shard = new int[]{shardId, numShards};
            return this;
        }

        public Builder maxRetries(int maxRetries) {
            this.maxRetries = Math.max(0, maxRetries);
            return this;
        }

        public Builder retryBaseDelayMs(long retryBaseDelayMs) {
            this.retryBaseDelayMs = retryBaseDelayMs;
            return this;
        }

        public Builder retryMaxDelayMs(long retryMaxDelayMs) {
            this.retryMaxDelayMs = retryMaxDelayMs;
            return this;
        }

        /** 客户端全局限流（QPS），官方各接口另有独立频控。 */
        public Builder requestsPerSecond(int requestsPerSecond) {
            this.requestsPerSecond = Math.max(1, requestsPerSecond);
            return this;
        }

        public Builder connectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
            return this;
        }

        public Builder readTimeoutMs(int readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
            return this;
        }

        public Builder writeTimeoutMs(int writeTimeoutMs) {
            this.writeTimeoutMs = writeTimeoutMs;
            return this;
        }

        public Builder reconnectBaseDelayMs(long reconnectBaseDelayMs) {
            this.reconnectBaseDelayMs = reconnectBaseDelayMs;
            return this;
        }

        public Builder reconnectMaxDelayMs(long reconnectMaxDelayMs) {
            this.reconnectMaxDelayMs = reconnectMaxDelayMs;
            return this;
        }

        /** 同一业务错误码/WS 关闭码连续失败达到该次数即熔断停止重连，默认 5 次；设为 0 关闭。 */
        public Builder reconnectSameErrorLimit(int reconnectSameErrorLimit) {
            this.reconnectSameErrorLimit = Math.max(0, reconnectSameErrorLimit);
            return this;
        }

        public Builder eventThreads(int eventThreads) {
            this.eventThreads = Math.max(1, eventThreads);
            return this;
        }

        /** 单个事件分区通道的队列容量，默认 512；队列满时丢弃新事件并计数告警。 */
        public Builder eventQueueCapacity(int eventQueueCapacity) {
            this.eventQueueCapacity = Math.max(16, eventQueueCapacity);
            return this;
        }

        /** 拦截器待决判定最长等待时间，默认 2000ms。 */
        public Builder decisionTimeoutMs(long decisionTimeoutMs) {
            this.decisionTimeoutMs = Math.max(0, decisionTimeoutMs);
            return this;
        }

        /** 启用内置重复事件去重（网关 Resume 补发场景），默认关闭。 */
        public Builder dedupeEnabled(boolean dedupeEnabled) {
            this.dedupeEnabled = dedupeEnabled;
            return this;
        }

        public Builder dedupeMaxEntries(int dedupeMaxEntries) {
            this.dedupeMaxEntries = Math.max(64, dedupeMaxEntries);
            return this;
        }

        public Builder dedupeTtlMs(long dedupeTtlMs) {
            this.dedupeTtlMs = Math.max(1_000, dedupeTtlMs);
            return this;
        }

        public QQBotConfig build() {
            return new QQBotConfig(this);
        }
    }
}