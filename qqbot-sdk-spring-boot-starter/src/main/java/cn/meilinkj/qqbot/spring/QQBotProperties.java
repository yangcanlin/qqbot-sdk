package cn.meilinkj.qqbot.spring;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.runtime.QQBotDefinition;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * QQ 机器人配置属性（前缀 {@code qqbot}，2.0+）。
 *
 * <p>一个应用可以同时跑多台机器人：{@code qqbot.bots.<名字>.*} 每台一段，
 * 没写的字段继承 {@code qqbot.shared.*}，两级都没写则用 SDK 默认值。</p>
 *
 * <p>{@code qqbot.bots} 也可以整段不写：应用带着零台机器人正常启动，
 * 之后由管理界面通过 {@code QQBotManager.add(...)} 或数据库配置源动态补进来。</p>
 *
 * <pre>
 * qqbot:
 *   shared:
 *     base-url: https://api.bot.qq.com
 *     intents: 33554432          # GROUP_AND_C2C_EVENT
 *     event-threads: 4
 *   bots:
 *     main:
 *       app-id: ${QQBOT_MAIN_APP_ID}
 *       app-secret: ${QQBOT_MAIN_APP_SECRET}
 *     backup:
 *       app-id: ${QQBOT_BACKUP_APP_ID}
 *       app-secret: ${QQBOT_BACKUP_APP_SECRET}
 *       passive: true            # 备机：保持连接但不派发业务事件
 *   attach-at-startup: true      # 应用就绪后按配置建实例，并按各台 autoStart 连接
 *   fail-on-unknown-bots: false  # 注解 bots= 写了不存在的实例名时是否让启动失败（默认只告警）
 * </pre>
 *
 * <p>凭证一律用环境变量注入，不要写进配置文件提交。</p>
 */
@ConfigurationProperties(prefix = "qqbot")
public class QQBotProperties {

    /** 是否装配机器人相关 Bean。 */
    private boolean enabled = true;

    /** 应用就绪后是否把配置源挂到管理器上（挂载即建实例，并按各台 autoStart 连接）；{@code qqbot.bots} 为空时跳过挂载。 */
    private boolean attachAtStartup = true;

    /**
     * 注解里写了 {@code bots="名字"} 但实例清单中没有这台机器人时，是否直接让启动失败。
     * 默认 false：挂载完成后打一条 WARN 并列出合法实例名。
     */
    private boolean failOnUnknownBots = false;

    /** 全局默认，bots.* 未配置的字段继承这里。 */
    private Settings shared = new Settings();

    /** 机器人实例，key 即实例名（插件归属、注解绑定、诊断都按这个名字寻址）。 */
    private Map<String, Settings> bots = new LinkedHashMap<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isAttachAtStartup() {
        return attachAtStartup;
    }

    public void setAttachAtStartup(boolean attachAtStartup) {
        this.attachAtStartup = attachAtStartup;
    }

    public boolean isFailOnUnknownBots() {
        return failOnUnknownBots;
    }

    public void setFailOnUnknownBots(boolean failOnUnknownBots) {
        this.failOnUnknownBots = failOnUnknownBots;
    }

    public Settings getShared() {
        return shared;
    }

    public void setShared(Settings shared) {
        this.shared = shared == null ? new Settings() : shared;
    }

    public Map<String, Settings> getBots() {
        return bots;
    }

    public void setBots(Map<String, Settings> bots) {
        this.bots = bots == null ? new LinkedHashMap<>() : new LinkedHashMap<>(bots);
    }

    /** 配置了哪些实例名。 */
    public List<String> botNames() {
        return List.copyOf(bots.keySet());
    }

    /** 解析为全部实例定义。 */
    public List<QQBotDefinition> toDefinitions() {
        List<QQBotDefinition> definitions = new ArrayList<>(bots.size());
        for (Map.Entry<String, Settings> entry : bots.entrySet()) {
            definitions.add(toDefinition(entry.getKey(), entry.getValue()));
        }
        return definitions;
    }

    /** 单台解析：本级与 {@code shared} 合并后构建。 */
    public QQBotDefinition toDefinition(String name, Settings bot) {
        Effective e = Effective.of(shared, bot);
        QQBotConfig config = QQBotConfig.builder(e.appId, e.appSecret)
                .baseUrl(e.baseUrl)
                .intents(e.intents)
                .shard(e.shardId, e.numShards)
                .maxRetries(e.maxRetries)
                .retryBaseDelayMs(e.retryBaseDelayMs)
                .retryMaxDelayMs(e.retryMaxDelayMs)
                .requestsPerSecond(e.requestsPerSecond)
                .connectTimeoutMs(e.connectTimeoutMs)
                .readTimeoutMs(e.readTimeoutMs)
                .writeTimeoutMs(e.writeTimeoutMs)
                .reconnectBaseDelayMs(e.reconnectBaseDelayMs)
                .reconnectMaxDelayMs(e.reconnectMaxDelayMs)
                .reconnectSameErrorLimit(e.reconnectSameErrorLimit)
                .eventThreads(e.eventThreads)
                .eventQueueCapacity(e.eventQueueCapacity)
                .decisionTimeoutMs(e.decisionTimeoutMs)
                .dedupeEnabled(e.dedupeEnabled)
                .dedupeMaxEntries(e.dedupeMaxEntries)
                .dedupeTtlMs(e.dedupeTtlMs)
                .build();
        return QQBotDefinition.builder(name, config)
                .autoStart(e.autoStart)
                .passive(e.passive)
                .tags(e.tags)
                .build();
    }

    /**
     * 启动期校验：只核对<b>已配置</b>的每台凭证齐全。
     *
     * <p>{@code qqbot.bots} 留空是合法形态：应用可以先不带任何机器人启动，实例在运行期由
     * {@link cn.meilinkj.qqbot.runtime.QQBotManager#add} 或可变配置源补进来，适合「界面里添加机器人」的托管型系统。</p>
     */
    public void validate() {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, Settings> entry : bots.entrySet()) {
            Effective e = Effective.of(shared, entry.getValue());
            if (isBlank(e.appId) || isBlank(e.appSecret)) {
                missing.add(entry.getKey());
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException(String.format(Locale.ROOT,
                    "以下机器人实例缺少 app-id/app-secret：%s（建议用环境变量注入，勿硬编码）", missing));
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * 一段配置：{@code qqbot.shared} 与每个 {@code qqbot.bots.<名字>} 共用本结构。
     * 除实例名外的字段全部允许不填，不填即继承上一级。
     */
    public static class Settings {

        private String appId;
        private String appSecret;
        private String baseUrl;
        private Long intents;
        private Integer shardId;
        private Integer numShards;
        private Integer maxRetries;
        private Long retryBaseDelayMs;
        private Long retryMaxDelayMs;
        private Integer requestsPerSecond;
        private Integer connectTimeoutMs;
        private Integer readTimeoutMs;
        private Integer writeTimeoutMs;
        private Long reconnectBaseDelayMs;
        private Long reconnectMaxDelayMs;
        private Integer reconnectSameErrorLimit;
        private Integer eventThreads;
        private Integer eventQueueCapacity;
        private Long decisionTimeoutMs;
        private Boolean dedupeEnabled;
        private Integer dedupeMaxEntries;
        private Long dedupeTtlMs;
        private Boolean autoStart;
        private Boolean passive;
        private Map<String, String> tags = new LinkedHashMap<>();

        public String getAppId() {
            return appId;
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getAppSecret() {
            return appSecret;
        }

        public void setAppSecret(String appSecret) {
            this.appSecret = appSecret;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public Long getIntents() {
            return intents;
        }

        public void setIntents(Long intents) {
            this.intents = intents;
        }

        public Integer getShardId() {
            return shardId;
        }

        public void setShardId(Integer shardId) {
            this.shardId = shardId;
        }

        public Integer getNumShards() {
            return numShards;
        }

        public void setNumShards(Integer numShards) {
            this.numShards = numShards;
        }

        public Integer getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(Integer maxRetries) {
            this.maxRetries = maxRetries;
        }

        public Long getRetryBaseDelayMs() {
            return retryBaseDelayMs;
        }

        public void setRetryBaseDelayMs(Long retryBaseDelayMs) {
            this.retryBaseDelayMs = retryBaseDelayMs;
        }

        public Long getRetryMaxDelayMs() {
            return retryMaxDelayMs;
        }

        public void setRetryMaxDelayMs(Long retryMaxDelayMs) {
            this.retryMaxDelayMs = retryMaxDelayMs;
        }

        public Integer getRequestsPerSecond() {
            return requestsPerSecond;
        }

        public void setRequestsPerSecond(Integer requestsPerSecond) {
            this.requestsPerSecond = requestsPerSecond;
        }

        public Integer getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(Integer connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public Integer getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(Integer readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        public Integer getWriteTimeoutMs() {
            return writeTimeoutMs;
        }

        public void setWriteTimeoutMs(Integer writeTimeoutMs) {
            this.writeTimeoutMs = writeTimeoutMs;
        }

        public Long getReconnectBaseDelayMs() {
            return reconnectBaseDelayMs;
        }

        public void setReconnectBaseDelayMs(Long reconnectBaseDelayMs) {
            this.reconnectBaseDelayMs = reconnectBaseDelayMs;
        }

        public Long getReconnectMaxDelayMs() {
            return reconnectMaxDelayMs;
        }

        public void setReconnectMaxDelayMs(Long reconnectMaxDelayMs) {
            this.reconnectMaxDelayMs = reconnectMaxDelayMs;
        }

        public Integer getReconnectSameErrorLimit() {
            return reconnectSameErrorLimit;
        }

        public void setReconnectSameErrorLimit(Integer reconnectSameErrorLimit) {
            this.reconnectSameErrorLimit = reconnectSameErrorLimit;
        }

        public Integer getEventThreads() {
            return eventThreads;
        }

        public void setEventThreads(Integer eventThreads) {
            this.eventThreads = eventThreads;
        }

        public Integer getEventQueueCapacity() {
            return eventQueueCapacity;
        }

        public void setEventQueueCapacity(Integer eventQueueCapacity) {
            this.eventQueueCapacity = eventQueueCapacity;
        }

        public Long getDecisionTimeoutMs() {
            return decisionTimeoutMs;
        }

        public void setDecisionTimeoutMs(Long decisionTimeoutMs) {
            this.decisionTimeoutMs = decisionTimeoutMs;
        }

        public Boolean getDedupeEnabled() {
            return dedupeEnabled;
        }

        public void setDedupeEnabled(Boolean dedupeEnabled) {
            this.dedupeEnabled = dedupeEnabled;
        }

        public Integer getDedupeMaxEntries() {
            return dedupeMaxEntries;
        }

        public void setDedupeMaxEntries(Integer dedupeMaxEntries) {
            this.dedupeMaxEntries = dedupeMaxEntries;
        }

        public Long getDedupeTtlMs() {
            return dedupeTtlMs;
        }

        public void setDedupeTtlMs(Long dedupeTtlMs) {
            this.dedupeTtlMs = dedupeTtlMs;
        }

        public Boolean getAutoStart() {
            return autoStart;
        }

        public void setAutoStart(Boolean autoStart) {
            this.autoStart = autoStart;
        }

        public Boolean getPassive() {
            return passive;
        }

        public void setPassive(Boolean passive) {
            this.passive = passive;
        }

        public Map<String, String> getTags() {
            return tags;
        }

        public void setTags(Map<String, String> tags) {
            this.tags = tags == null ? new LinkedHashMap<>() : new LinkedHashMap<>(tags);
        }
    }

    /** 合并 {@code shared → bot} 后的有效配置，未填写的字段取 SDK 默认值。 */
    private record Effective(String appId, String appSecret, String baseUrl, long intents, int shardId,
                             int numShards, int maxRetries, long retryBaseDelayMs, long retryMaxDelayMs,
                             int requestsPerSecond, int connectTimeoutMs, int readTimeoutMs, int writeTimeoutMs,
                             long reconnectBaseDelayMs, long reconnectMaxDelayMs, int reconnectSameErrorLimit,
                             int eventThreads, int eventQueueCapacity, long decisionTimeoutMs,
                             boolean dedupeEnabled, int dedupeMaxEntries, long dedupeTtlMs,
                             boolean autoStart, boolean passive, Map<String, String> tags) {

        private static final Settings SDK_DEFAULTS = sdkDefaults();

        private static Effective of(Settings shared, Settings bot) {
            Settings parent = inherit(or(shared, new Settings()), SDK_DEFAULTS);
            Settings self = or(bot, new Settings());
            Map<String, String> tags = new LinkedHashMap<>(parent.getTags());
            tags.putAll(self.getTags());
            return new Effective(
                    pick(self.getAppId(), parent.getAppId()),
                    pick(self.getAppSecret(), parent.getAppSecret()),
                    pick(self.getBaseUrl(), parent.getBaseUrl()),
                    pick(self.getIntents(), parent.getIntents()),
                    pick(self.getShardId(), parent.getShardId()),
                    pick(self.getNumShards(), parent.getNumShards()),
                    pick(self.getMaxRetries(), parent.getMaxRetries()),
                    pick(self.getRetryBaseDelayMs(), parent.getRetryBaseDelayMs()),
                    pick(self.getRetryMaxDelayMs(), parent.getRetryMaxDelayMs()),
                    pick(self.getRequestsPerSecond(), parent.getRequestsPerSecond()),
                    pick(self.getConnectTimeoutMs(), parent.getConnectTimeoutMs()),
                    pick(self.getReadTimeoutMs(), parent.getReadTimeoutMs()),
                    pick(self.getWriteTimeoutMs(), parent.getWriteTimeoutMs()),
                    pick(self.getReconnectBaseDelayMs(), parent.getReconnectBaseDelayMs()),
                    pick(self.getReconnectMaxDelayMs(), parent.getReconnectMaxDelayMs()),
                    pick(self.getReconnectSameErrorLimit(), parent.getReconnectSameErrorLimit()),
                    pick(self.getEventThreads(), parent.getEventThreads()),
                    pick(self.getEventQueueCapacity(), parent.getEventQueueCapacity()),
                    pick(self.getDecisionTimeoutMs(), parent.getDecisionTimeoutMs()),
                    pick(self.getDedupeEnabled(), parent.getDedupeEnabled()),
                    pick(self.getDedupeMaxEntries(), parent.getDedupeMaxEntries()),
                    pick(self.getDedupeTtlMs(), parent.getDedupeTtlMs()),
                    pick(self.getAutoStart(), parent.getAutoStart()),
                    pick(self.getPassive(), parent.getPassive()),
                    tags);
        }

        /** 用上一级补齐本级未填写的字段，得到一份"本级 + 上一级默认"的配置。 */
        private static Settings inherit(Settings level, Settings fallback) {
            Settings merged = new Settings();
            merged.setAppId(pick(level.getAppId(), fallback.getAppId()));
            merged.setAppSecret(pick(level.getAppSecret(), fallback.getAppSecret()));
            merged.setBaseUrl(pick(level.getBaseUrl(), fallback.getBaseUrl()));
            merged.setIntents(pick(level.getIntents(), fallback.getIntents()));
            merged.setShardId(pick(level.getShardId(), fallback.getShardId()));
            merged.setNumShards(pick(level.getNumShards(), fallback.getNumShards()));
            merged.setMaxRetries(pick(level.getMaxRetries(), fallback.getMaxRetries()));
            merged.setRetryBaseDelayMs(pick(level.getRetryBaseDelayMs(), fallback.getRetryBaseDelayMs()));
            merged.setRetryMaxDelayMs(pick(level.getRetryMaxDelayMs(), fallback.getRetryMaxDelayMs()));
            merged.setRequestsPerSecond(pick(level.getRequestsPerSecond(), fallback.getRequestsPerSecond()));
            merged.setConnectTimeoutMs(pick(level.getConnectTimeoutMs(), fallback.getConnectTimeoutMs()));
            merged.setReadTimeoutMs(pick(level.getReadTimeoutMs(), fallback.getReadTimeoutMs()));
            merged.setWriteTimeoutMs(pick(level.getWriteTimeoutMs(), fallback.getWriteTimeoutMs()));
            merged.setReconnectBaseDelayMs(pick(level.getReconnectBaseDelayMs(), fallback.getReconnectBaseDelayMs()));
            merged.setReconnectMaxDelayMs(pick(level.getReconnectMaxDelayMs(), fallback.getReconnectMaxDelayMs()));
            merged.setReconnectSameErrorLimit(
                    pick(level.getReconnectSameErrorLimit(), fallback.getReconnectSameErrorLimit()));
            merged.setEventThreads(pick(level.getEventThreads(), fallback.getEventThreads()));
            merged.setEventQueueCapacity(pick(level.getEventQueueCapacity(), fallback.getEventQueueCapacity()));
            merged.setDecisionTimeoutMs(pick(level.getDecisionTimeoutMs(), fallback.getDecisionTimeoutMs()));
            merged.setDedupeEnabled(pick(level.getDedupeEnabled(), fallback.getDedupeEnabled()));
            merged.setDedupeMaxEntries(pick(level.getDedupeMaxEntries(), fallback.getDedupeMaxEntries()));
            merged.setDedupeTtlMs(pick(level.getDedupeTtlMs(), fallback.getDedupeTtlMs()));
            merged.setAutoStart(pick(level.getAutoStart(), fallback.getAutoStart()));
            merged.setPassive(pick(level.getPassive(), fallback.getPassive()));
            Map<String, String> tags = new LinkedHashMap<>(fallback.getTags());
            tags.putAll(level.getTags());
            merged.setTags(tags);
            return merged;
        }

        private static Settings or(Settings value, Settings fallback) {
            return value == null ? fallback : value;
        }

        /**
         * SDK 默认值取自一份最小配置，避免这里与核心配置重复维护常量；
         * {@code appId/appSecret} 与连接行为字段保持为 null（不填则报错或使用核心默认）。
         */
        private static Settings sdkDefaults() {
            QQBotConfig config = QQBotConfig.builder("defaults", "defaults").build();
            Settings defaults = new Settings();
            defaults.setBaseUrl(config.getBaseUrl());
            defaults.setIntents(config.getIntents());
            defaults.setShardId(config.getShard()[0]);
            defaults.setNumShards(config.getShard()[1]);
            defaults.setMaxRetries(config.getMaxRetries());
            defaults.setRetryBaseDelayMs(config.getRetryBaseDelayMs());
            defaults.setRetryMaxDelayMs(config.getRetryMaxDelayMs());
            defaults.setRequestsPerSecond(config.getRequestsPerSecond());
            defaults.setConnectTimeoutMs(config.getConnectTimeoutMs());
            defaults.setReadTimeoutMs(config.getReadTimeoutMs());
            defaults.setWriteTimeoutMs(config.getWriteTimeoutMs());
            defaults.setReconnectBaseDelayMs(config.getReconnectBaseDelayMs());
            defaults.setReconnectMaxDelayMs(config.getReconnectMaxDelayMs());
            defaults.setReconnectSameErrorLimit(config.getReconnectSameErrorLimit());
            defaults.setEventThreads(config.getEventThreads());
            defaults.setEventQueueCapacity(config.getEventQueueCapacity());
            defaults.setDecisionTimeoutMs(config.getDecisionTimeoutMs());
            defaults.setDedupeEnabled(config.isDedupeEnabled());
            defaults.setDedupeMaxEntries(config.getDedupeMaxEntries());
            defaults.setDedupeTtlMs(config.getDedupeTtlMs());
            defaults.setAutoStart(true);
            defaults.setPassive(false);
            return defaults;
        }

        private static String pick(String self, String parent) {
            return self != null && !self.isBlank() ? self : parent;
        }

        private static long pick(Long self, Long parent) {
            return self != null ? self : require(parent, "intents");
        }

        private static int pick(Integer self, Integer parent) {
            return self != null ? self : require(parent, "数值项");
        }

        private static boolean pick(Boolean self, Boolean parent) {
            return self != null ? self : require(parent, "布尔项");
        }

        private static <T> T require(T value, String field) {
            if (value == null) {
                throw new IllegalStateException("配置项 " + field + " 缺少有效值");
            }
            return value;
        }
    }
}
