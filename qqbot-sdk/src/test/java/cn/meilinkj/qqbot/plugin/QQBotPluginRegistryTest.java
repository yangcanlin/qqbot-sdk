package cn.meilinkj.qqbot.plugin;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.event.QQBotScope;
import cn.meilinkj.qqbot.runtime.QQBot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 插件注册表测试：安装顺序（先登记再预热、预热期间不接事件）、bind/onEnable 失败回滚、
 * 停用与卸载的登记撤销、required 保护、钩子超时。
 */
class QQBotPluginRegistryTest {

    /** 只用来触发分发链路的探针事件。 */
    static class PingEvent extends BotEvent {
    }

    private QQBot bot;
    private QQBotPluginRegistry registry;

    @BeforeEach
    void setUp() {
        bot = QQBot.of("plugin-test", QQBotConfig.builder("app-id", "app-secret").build());
        registry = bot.plugins();
    }

    @AfterEach
    void tearDown() {
        bot.close();
    }

    /** 安装插件并在预热钩子里卡住，用于观察 bind→预热→开闸的次序。 */
    private static final class WarmPlugin implements QQBotPlugin {
        final List<String> trace = new CopyOnWriteArrayList<>();
        final AtomicInteger hits = new AtomicInteger();
        final CountDownLatch insideEnable = new CountDownLatch(1);
        final CountDownLatch releaseEnable = new CountDownLatch(1);

        @Override
        public String id() {
            return "warm";
        }

        @Override
        public void bind(QQBotScope scope) {
            trace.add("bind");
            scope.on(PingEvent.class).register(e -> hits.incrementAndGet());
        }

        @Override
        public void onEnable(QQBot bot) {
            trace.add("enable-start");
            insideEnable.countDown();
            try {
                releaseEnable.await(4, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            trace.add("enable-end");
        }
    }

    /** 简单计数插件，用于观察开关与登记撤销。 */
    private static final class CountPlugin implements QQBotPlugin {
        final AtomicInteger hits = new AtomicInteger();
        final AtomicBoolean disabled = new AtomicBoolean();
        private final String id;
        private final boolean required;

        CountPlugin(String id) {
            this(id, false);
        }

        CountPlugin(String id, boolean required) {
            this.id = id;
            this.required = required;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public boolean required() {
            return required;
        }

        @Override
        public void bind(QQBotScope scope) {
            scope.on(PingEvent.class).register(e -> hits.incrementAndGet());
        }

        @Override
        public void onDisable(QQBot bot) {
            disabled.set(true);
        }
    }

    @Test
    void bindRunsBeforeEnableAndWarmUpBlocksDelivery() throws Exception {
        WarmPlugin plugin = new WarmPlugin();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread installer = new Thread(() -> {
            try {
                registry.register(plugin);
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        installer.setDaemon(true);
        installer.start();

        assertTrue(plugin.insideEnable.await(3, TimeUnit.SECONDS), "onEnable 应在 bind 之后被调用");
        bot.bus().dispatch(new PingEvent());
        Thread.sleep(150);
        assertEquals(0, plugin.hits.get(), "onEnable 预热期间登记的开关必须还是关着的");

        plugin.releaseEnable.countDown();
        installer.join(3_000);
        assertNull(failure.get(), "安装不应失败: " + failure.get());
        assertEquals(List.of("bind", "enable-start", "enable-end"), plugin.trace);

        bot.bus().dispatch(new PingEvent());
        assertTrue(waitUntil(() -> plugin.hits.get() == 1), "安装完成后应正常接收事件");
    }

    @Test
    void bindFailureRollsBackRegistration() {
        QQBotPlugin plugin = new QQBotPlugin() {
            @Override
            public String id() {
                return "bad-bind";
            }

            @Override
            public void bind(QQBotScope scope) {
                scope.on(PingEvent.class).register(e -> {
                });
                throw new IllegalStateException("登记到一半失败");
            }
        };

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> registry.register(plugin));
        assertTrue(error.getMessage().contains("bind"), error.getMessage());
        assertFalse(registry.contains("bad-bind"));
        assertEquals(0, bot.bus().handles("bad-bind").size(), "bind 失败后本次登记必须全部撤销");
    }

    @Test
    void onEnableFailureRollsBackInstallation() {
        QQBotPlugin plugin = new QQBotPlugin() {
            @Override
            public String id() {
                return "bad-enable";
            }

            @Override
            public void bind(QQBotScope scope) {
                scope.on(PingEvent.class).register(e -> {
                });
            }

            @Override
            public void onEnable(QQBot bot) {
                throw new IllegalStateException("预热失败");
            }
        };

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> registry.register(plugin));
        assertTrue(error.getMessage().contains("onEnable"), error.getMessage());
        assertFalse(registry.contains("bad-enable"));
        assertEquals(0, bot.bus().handles("bad-enable").size(), "onEnable 失败后不能留下悬空登记");
    }

    @Test
    void duplicatePluginIdIsRejected() {
        registry.register(new CountPlugin("counter"));

        assertThrows(IllegalStateException.class, () -> registry.register(new CountPlugin("counter")));
        assertEquals(1, registry.list().size());
    }

    @Test
    void disableStopsDeliveryAndEnableResumes() throws Exception {
        CountPlugin plugin = new CountPlugin("counter");
        registry.register(plugin);

        bot.bus().dispatch(new PingEvent());
        assertTrue(waitUntil(() -> plugin.hits.get() == 1));

        assertTrue(registry.disable("counter"), "首次停用应发生状态变化");
        assertFalse(registry.disable("counter"), "已停用再停用不再变化");
        bot.bus().dispatch(new PingEvent());
        Thread.sleep(150);
        assertEquals(1, plugin.hits.get(), "停用后不应再接事件");
        assertEquals(1, bot.bus().handles("counter").size(), "停用保留登记，只是关掉开关");
        assertFalse(registry.find("counter").orElseThrow().enabled());

        assertTrue(registry.enable("counter"));
        bot.bus().dispatch(new PingEvent());
        assertTrue(waitUntil(() -> plugin.hits.get() == 2), "恢复后应重新接收事件");
    }

    @Test
    void requiredPluginRefusesDisableAndUnregister() {
        registry.register(new CountPlugin("guard", true));

        assertThrows(IllegalStateException.class, () -> registry.disable("guard"));
        assertThrows(IllegalStateException.class, () -> registry.unregister("guard"));
        assertTrue(registry.contains("guard"));
    }

    @Test
    void unregisterRevokesItsOwnHandlesOnly() throws Exception {
        CountPlugin keep = new CountPlugin("keep");
        CountPlugin drop = new CountPlugin("drop");
        registry.register(keep);
        registry.register(drop);

        assertTrue(registry.unregister("drop"));
        assertEquals(0, bot.bus().handles("drop").size(), "卸载要撤销该插件的全部登记");
        assertEquals(1, bot.bus().handles("keep").size());
        assertFalse(registry.contains("drop"));

        bot.bus().dispatch(new PingEvent());
        assertTrue(waitUntil(() -> keep.hits.get() == 1));
        Thread.sleep(100);
        assertEquals(0, drop.hits.get());
    }

    @Test
    void botCloseUninstallsEveryPlugin() {
        CountPlugin a = new CountPlugin("a");
        CountPlugin b = new CountPlugin("b", true);
        registry.register(a);
        registry.register(b);

        bot.close();

        assertEquals(0, registry.list().size());
        assertTrue(a.disabled.get(), "释放时应调用 onDisable");
        assertTrue(b.disabled.get(), "required 插件在实例释放时同样要卸载");
    }

    @Test
    void bindTimeoutFailsInstallationAndRollsBack() {
        QQBotPlugin plugin = new QQBotPlugin() {
            @Override
            public String id() {
                return "stuck-bind";
            }

            @Override
            public void bind(QQBotScope scope) {
                scope.on(PingEvent.class).register(e -> {
                });
                try {
                    Thread.sleep(30_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };

        long start = System.currentTimeMillis();
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> registry.register(plugin));
        long cost = System.currentTimeMillis() - start;

        assertTrue(error.getMessage().contains("bind"), error.getMessage());
        assertTrue(cost >= 4_000 && cost < 15_000, "钩子超时应在 5 秒左右生效，实际 " + cost + "ms");
        assertFalse(registry.contains("stuck-bind"));
        assertEquals(0, bot.bus().handles("stuck-bind").size(), "超时视为 bind 失败，登记必须回滚");
    }

    private static boolean waitUntil(Condition condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3_000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.holds()) {
                return true;
            }
            Thread.sleep(10);
        }
        return condition.holds();
    }

    /** 轮询等待条件成立，避免依赖事件线程的调度顺序。 */
    private interface Condition {
        boolean holds();
    }
}
