package cn.meilinkj.qqbot.runtime;

import cn.meilinkj.qqbot.core.QQBotConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 多实例管理器测试：增量同步、装配失败只跳过该机启动、关闭与替换配置源后的推送语义。
 */
class QQBotManagerTest {

    private QQBotManager manager;

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.close();
        }
    }

    /** 指向必然拒绝连接的本地端口：网关启动是异步的，测试只关心实例状态。 */
    private static QQBotConfig config(String appId) {
        return QQBotConfig.builder(appId, "test-secret")
                .baseUrl("http://127.0.0.1:1")
                .reconnectBaseDelayMs(5)
                .reconnectMaxDelayMs(20)
                .reconnectSameErrorLimit(2)
                .build();
    }

    private static QQBotDefinition definition(String name, boolean autoStart) {
        return QQBotDefinition.builder(name, config("app-" + name)).autoStart(autoStart).build();
    }

    @Test
    void syncAddsUpdatesRemovesAndKeepsUnchanged() {
        manager = new QQBotManager();
        manager.sync(List.of(definition("main", false), definition("backup", false)));
        assertEquals(List.of("main", "backup"), manager.names());

        QQBot same = manager.get("main");
        QQBotManager.Diff diff = manager.sync(List.of(definition("main", false), definition("new", false)));

        assertEquals(List.of("new"), diff.added());
        assertEquals(List.of(), diff.updated());
        assertEquals(List.of("backup"), diff.removed());
        assertEquals(List.of("main"), diff.unchanged());
        assertSame(same, manager.get("main"), "定义未变的实例应原样保留，不做重建");
        assertEquals(List.of("main", "new"), manager.names());
    }

    @Test
    void configSourcePushDrivesInstancesDynamically() {
        manager = new QQBotManager();
        InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource();
        source.put(definition("main", false));
        source.put(definition("backup", false));
        manager.attach(source);
        QQBot same = manager.get("main");

        source.replaceAll(List.of(definition("main", false), definition("new", false)));

        assertEquals(List.of("main", "new"), manager.names(), "配置源推送应立刻增量同步实例");
        assertSame(same, manager.get("main"), "未变的实例不因推送而重建");
        source.remove("new");
        assertEquals(List.of("main"), manager.names());
    }

    @Test
    void manualAddIsOverriddenByNextSourcePush() {
        manager = new QQBotManager();
        InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource();
        source.put(definition("main", false));
        manager.attach(source);

        manager.add(definition("ui", false));
        assertTrue(manager.names().contains("ui"), "挂载配置源后仍允许手工加实例");

        source.put(definition("ops", false));
        assertEquals(List.of("main", "ops"), manager.names(),
                "配置源是实例清单的唯一真相：手工加的那台不在源里，下一次推送按源同步掉");
    }

    @Test
    void rebuiltInstanceReplacesTheOldBot() {
        manager = new QQBotManager();
        manager.add(definition("main", false));
        QQBot old = manager.get("main");

        QQBotManager.Diff diff = manager.sync(List.of(
                QQBotDefinition.builder("main", config("app-main")).autoStart(false).passive(true).build()));

        assertEquals(List.of("main"), diff.updated());
        assertNotEquals(old, manager.get("main"), "定义变化后应换成新实例");
        assertTrue(manager.get("main").isPassive());
    }

    @Test
    void assemblyFailureSkipsAutoStartOnlyForThatBot() {
        manager = new QQBotManager();
        List<String> assembled = new CopyOnWriteArrayList<>();
        AtomicInteger removed = new AtomicInteger();
        manager.addListener(new QQBotManagerListener() {
            @Override
            public void onBotAdded(QQBot bot) {
                assembled.add(bot.name());
                if ("broken".equals(bot.name())) {
                    throw new IllegalStateException("订阅装配失败");
                }
            }

            @Override
            public void onBotRemoved(QQBot bot) {
                removed.incrementAndGet();
            }
        });
        InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource(List.of(
                definition("broken", true), definition("healthy", true)));

        manager.attach(source);

        assertEquals(List.of("broken", "healthy"), assembled);
        // 装配失败的那台保持注册但不连网关，避免"连上了却没人处理事件"
        assertEquals(QQBotStatus.STOPPED, manager.get("broken").status());
        assertNotEquals(QQBotStatus.STOPPED, manager.get("healthy").status());

        manager.remove("healthy");
        assertEquals(1, removed.get());
    }

    @Test
    void closeStopsReactingToConfigPushesAndRejectsMutation() {
        manager = new QQBotManager();
        InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource(List.of(definition("main", false)));
        manager.attach(source);
        assertEquals(List.of("main"), manager.names());

        manager.close();

        assertTrue(manager.isClosed());
        source.put(definition("late", false));
        assertEquals(0, manager.bots().size(), "关闭后配置源再怎么推送都不该重建实例");
        assertThrows(IllegalStateException.class, () -> manager.attach(source));
        assertThrows(IllegalStateException.class, () -> manager.add(definition("x", false)));
        assertThrows(IllegalStateException.class, () -> manager.update(definition("x", false)));
        assertNull(manager.source());
        manager = null;
    }

    @Test
    void pushFromReplacedSourceIsIgnored() {
        manager = new QQBotManager();
        InMemoryQQBotConfigSource first = new InMemoryQQBotConfigSource(List.of(definition("a", false)));
        InMemoryQQBotConfigSource second = new InMemoryQQBotConfigSource(List.of(definition("b", false)));
        manager.attach(first);
        manager.attach(second);
        assertEquals(List.of("b"), manager.names(), "换配置源按新源全量同步，新源没有的实例被释放");

        first.put(definition("ghost", false));
        first.remove("a");

        assertEquals(List.of("b"), manager.names(), "已替换掉的配置源推送应被忽略");
    }

    @Test
    void duplicateNamesInOneSyncAreRejected() {
        manager = new QQBotManager();
        manager.add(definition("main", false));

        assertThrows(IllegalArgumentException.class,
                () -> manager.sync(List.of(definition("dup", false), definition("dup", false))));
        assertThrows(IllegalStateException.class, () -> manager.add(definition("main", false)),
                "同名实例已存在时应报错，让调用方改用 update");
    }
}
