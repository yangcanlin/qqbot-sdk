package cn.meilinkj.qqbot.runtime;

import cn.meilinkj.qqbot.core.QQBotConfig;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 一台机器人实例的定义（2.0+）：名字 + 配置 + 启动态 + 标签。
 *
 * <p>名字是实例的稳定标识：插件归属、注解绑定、动态增删改与诊断输出都按名字寻址。
 * 同名字的定义发生变化时，{@link QQBotManager} 会关闭旧实例并按新配置重建。</p>
 *
 * <pre>{@code
 * QQBotDefinition main = QQBotDefinition.of("main",
 *         QQBotConfig.builder(appId, appSecret).intents(Intents.of(...)).build());
 *
 * QQBotDefinition backup = QQBotDefinition.builder("backup", config)
 *         .autoStart(true)
 *         .passive(true)          // 备机：连接但事件不派发
 *         .tag("room", "sh-1")
 *         .build();
 * }</pre>
 */
public final class QQBotDefinition {

    private final String name;
    private final QQBotConfig config;
    private final boolean autoStart;
    private final boolean passive;
    private final Map<String, String> tags;

    private QQBotDefinition(Builder b) {
        this.name = normalizeName(b.name);
        this.config = Objects.requireNonNull(b.config, "config 不能为空");
        this.autoStart = b.autoStart;
        this.passive = b.passive;
        this.tags = Map.copyOf(b.tags);
    }

    /** 默认自动启动、非备机。 */
    public static QQBotDefinition of(String name, QQBotConfig config) {
        return builder(name, config).build();
    }

    public static Builder builder(String name, QQBotConfig config) {
        return new Builder(name, config);
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("机器人实例名字不能为空");
        }
        String trimmed = name.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '-' && c != '_' && c != '.') {
                throw new IllegalArgumentException("机器人实例名字只允许字母、数字、'-'、'_'、'.'，当前: " + name);
            }
        }
        return trimmed;
    }

    public String name() {
        return name;
    }

    public QQBotConfig config() {
        return config;
    }

    /** 是否随管理器启动自动连接网关。 */
    public boolean autoStart() {
        return autoStart;
    }

    /** 备机模式：保持网关连接与生命周期回调，但事件不派发给处理器。 */
    public boolean passive() {
        return passive;
    }

    /** 自定义标签，供宿主自己按环境分组，SDK 不参与语义。 */
    public Map<String, String> tags() {
        return tags;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof QQBotDefinition other)) {
            return false;
        }
        return name.equals(other.name) && autoStart == other.autoStart && passive == other.passive
                && tags.equals(other.tags) && config.equals(other.config);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, config, autoStart, passive, tags);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "QQBotDefinition[name=%s appId=%s autoStart=%s passive=%s tags=%s]",
                name, config.getAppId(), autoStart, passive, tags);
    }

    /** 定义构造器。 */
    public static final class Builder {

        private final String name;
        private final QQBotConfig config;
        private boolean autoStart = true;
        private boolean passive;
        private Map<String, String> tags = new java.util.LinkedHashMap<>();

        private Builder(String name, QQBotConfig config) {
            this.name = name;
            this.config = config;
        }

        public Builder autoStart(boolean autoStart) {
            this.autoStart = autoStart;
            return this;
        }

        public Builder passive(boolean passive) {
            this.passive = passive;
            return this;
        }

        public Builder tag(String key, String value) {
            tags.put(Objects.requireNonNull(key), value);
            return this;
        }

        public Builder tags(Map<String, String> tags) {
            this.tags = new java.util.LinkedHashMap<>(tags);
            return this;
        }

        public QQBotDefinition build() {
            return new QQBotDefinition(this);
        }
    }
}
