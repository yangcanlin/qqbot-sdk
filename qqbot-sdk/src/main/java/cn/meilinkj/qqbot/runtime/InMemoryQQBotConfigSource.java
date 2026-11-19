package cn.meilinkj.qqbot.runtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 内存配置源（2.0+）：SDK 内置，用于运行时手工增删机器人，也用作外部数据源的兜底。
 *
 * <pre>{@code
 * InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource();
 * source.put(QQBotDefinition.of("main", mainConfig));
 *
 * QQBotManager manager = new QQBotManager().attach(source);
 * source.put(QQBotDefinition.builder("ops", opsConfig).build());   // 自动同步，新实例即刻上线
 * source.remove("ops");                                            // 自动断开并释放
 * }</pre>
 */
public final class InMemoryQQBotConfigSource implements QQBotConfigSource {

    private static final Logger log = LoggerFactory.getLogger(InMemoryQQBotConfigSource.class);

    private final Map<String, QQBotDefinition> definitions = new LinkedHashMap<>();
    private final List<QQBotConfigChangeListener> listeners = new ArrayList<>();

    /** 用一组定义初始化。 */
    public InMemoryQQBotConfigSource(Collection<QQBotDefinition> initial) {
        Objects.requireNonNull(initial, "initial 不能为空");
        initial.forEach(this::store);
    }

    public InMemoryQQBotConfigSource() {
        this(List.of());
    }

    @Override
    public synchronized List<QQBotDefinition> load() {
        return List.copyOf(definitions.values());
    }

    @Override
    public synchronized void onChange(QQBotConfigChangeListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener 不能为空"));
    }

    /** 新增或替换一台定义（按名字判定），随后推送全量变更。 */
    public synchronized InMemoryQQBotConfigSource put(QQBotDefinition definition) {
        store(definition);
        notifyChanged();
        return this;
    }

    /** 移除一台定义；不存在时返回 false 且不推送。 */
    public synchronized boolean remove(String name) {
        if (definitions.remove(name) == null) {
            return false;
        }
        notifyChanged();
        return true;
    }

    /** 用新的全量集合替换现有内容。 */
    public synchronized InMemoryQQBotConfigSource replaceAll(Collection<QQBotDefinition> newDefinitions) {
        definitions.clear();
        newDefinitions.forEach(this::store);
        notifyChanged();
        return this;
    }

    public synchronized Optional<QQBotDefinition> find(String name) {
        return Optional.ofNullable(definitions.get(name));
    }

    public synchronized int size() {
        return definitions.size();
    }

    private void store(QQBotDefinition definition) {
        Objects.requireNonNull(definition, "definition 不能为空");
        definitions.put(definition.name(), definition);
    }

    private void notifyChanged() {
        if (listeners.isEmpty()) {
            return;
        }
        List<QQBotDefinition> snapshot = load();
        for (QQBotConfigChangeListener listener : List.copyOf(listeners)) {
            try {
                listener.definitionsChanged(snapshot);
            } catch (RuntimeException e) {
                log.error("配置源变更回调异常，忽略并继续通知其余监听", e);
            }
        }
    }
}
