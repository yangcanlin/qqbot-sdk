package cn.meilinkj.qqbot.core.gateway;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.event.QQBotEventBus;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * GatewayClient 重连终态测试：凭证永久错误停连、同一错误码熔断、fatal 后显式 start() 重启、
 * 换连代际守卫（老连接的迟到 onClose 不再排重连）与网关坏数据兜底。
 * 错误码分类依据官方 https://bot.q.qq.com/wiki/develop/api-v2/openapi/error/error.html 公共错误码。
 */
class GatewayClientReconnectTest {

    private MockWebServer server;
    private OkHttpClient httpClient;
    private HttpApiClient http;
    private QQBotEventBus bus;
    private GatewayClient gateway;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        httpClient = new OkHttpClient();
    }

    private void build(int sameErrorLimit) {
        build(5, 20, sameErrorLimit);
    }

    private void build(long reconnectBaseDelayMs, long reconnectMaxDelayMs, int sameErrorLimit) {
        QQBotConfig config = QQBotConfig.builder("app-id", "app-secret")
                .baseUrl(server.url("/").toString().replaceAll("/$", ""))
                .reconnectBaseDelayMs(reconnectBaseDelayMs)
                .reconnectMaxDelayMs(reconnectMaxDelayMs)
                .reconnectSameErrorLimit(sameErrorLimit)
                .build();
        AccessTokenManager tokenManager = new AccessTokenManager(config, httpClient);
        http = new HttpApiClient(config, tokenManager, httpClient);
        bus = new QQBotEventBus(config, "reconnect-test");
        gateway = new GatewayClient(config, tokenManager, http, bus);
    }

    @AfterEach
    void tearDown() throws IOException {
        if (gateway != null) {
            gateway.shutdown();
        }
        if (bus != null) {
            bus.shutdown();
        }
        if (http != null) {
            http.shutdown();
        }
        server.shutdown();
    }

    private static final String FATAL_10004 = "{\"code\":10004,\"message\":\"机器人不存在\"}";
    private static final String RETRYABLE_11242 = "{\"code\":11242,\"message\":\"校验 token 失败，系统错误\"}";

    @Test
    void permanentAuthErrorStopsReconnectAndNotifiesFatal() throws Exception {
        build(5);
        AtomicInteger reconnectPlans = new AtomicInteger();
        AtomicInteger fatalCalls = new AtomicInteger();
        CountDownLatch fatalLatch = new CountDownLatch(1);
        gateway.addLifecycleListener(new GatewayLifecycleListener() {
            @Override
            public void onReconnecting(int attempt, long delayMs, String mode) {
                reconnectPlans.incrementAndGet();
            }

            @Override
            public void onFatal(int code, String message) {
                assertEquals(10004, code);
                fatalCalls.incrementAndGet();
                fatalLatch.countDown();
            }
        });
        server.enqueue(new MockResponse().setBody(FATAL_10004));

        gateway.start();

        assertTrue(fatalLatch.await(5, TimeUnit.SECONDS), "应回调 onFatal");
        assertTrue(gateway.isFatal());
        assertEquals(10004, gateway.getFatalCode());
        // 永久错误直接停连：不进入退避重连，且只发起过一次请求
        assertEquals(0, reconnectPlans.get());
        assertEquals(1, server.getRequestCount());
        Thread.sleep(300);
        assertEquals(1, server.getRequestCount(), "停连后不应再有任何请求");
        assertEquals(1, fatalCalls.get(), "onFatal 只应回调一次");
    }

    @Test
    void breakerTripsAfterSameRetryableCodeLimit() throws Exception {
        build(3);
        AtomicInteger reconnectPlans = new AtomicInteger();
        AtomicInteger lastFatalCode = new AtomicInteger();
        CountDownLatch fatalLatch = new CountDownLatch(1);
        gateway.addLifecycleListener(new GatewayLifecycleListener() {
            @Override
            public void onReconnecting(int attempt, long delayMs, String mode) {
                reconnectPlans.incrementAndGet();
            }

            @Override
            public void onFatal(int code, String message) {
                lastFatalCode.set(code);
                fatalLatch.countDown();
            }
        });
        for (int i = 0; i < 10; i++) {
            server.enqueue(new MockResponse().setBody(RETRYABLE_11242));
        }

        gateway.start();

        assertTrue(fatalLatch.await(5, TimeUnit.SECONDS), "同码熔断后应回调 onFatal");
        assertTrue(gateway.isFatal());
        assertEquals(11242, lastFatalCode.get());
        // 第 3 次同码失败触发熔断：共 3 次请求、2 次重连计划
        assertEquals(3, server.getRequestCount());
        assertEquals(2, reconnectPlans.get());
        Thread.sleep(300);
        assertEquals(3, server.getRequestCount(), "熔断后不应再有任何请求");
    }

    @Test
    void startAfterFatalClearsTerminalState() throws Exception {
        build(5);
        AtomicInteger fatalCalls = new AtomicInteger();
        CountDownLatch firstFatal = new CountDownLatch(1);
        CountDownLatch secondFatal = new CountDownLatch(1);
        gateway.addLifecycleListener(new GatewayLifecycleListener() {
            @Override
            public void onFatal(int code, String message) {
                if (fatalCalls.incrementAndGet() >= 2) {
                    secondFatal.countDown();
                } else {
                    firstFatal.countDown();
                }
            }
        });
        server.enqueue(new MockResponse().setBody(FATAL_10004));

        gateway.start();
        assertTrue(firstFatal.await(5, TimeUnit.SECONDS));
        assertTrue(gateway.isFatal());

        // 显式 start() 清除终态并重新发起连接；凭证仍未修复，会再次进入 fatal
        server.enqueue(new MockResponse().setBody(FATAL_10004));
        gateway.start();
        assertTrue(secondFatal.await(5, TimeUnit.SECONDS), "重启后应再次失败并回调 onFatal");
        assertEquals(2, fatalCalls.get());
        assertEquals(2, server.getRequestCount());
    }

    /**
     * 双连守卫：换连后代际自增，老连接迟到的 onClose 不能再排一次重连，
     * 否则一次 start() 会滚出多条并行连接。
     */
    @Test
    void staleConnectionCloseDoesNotScheduleReconnect() throws Exception {
        // 重连延迟拉大，保证测试窗口内只有计划回调、没有真的再连
        build(60_000, 60_000, 5);
        AtomicInteger reconnectPlans = new AtomicInteger();
        gateway.addLifecycleListener(new GatewayLifecycleListener() {
            @Override
            public void onReconnecting(int attempt, long delayMs, String mode) {
                reconnectPlans.incrementAndGet();
            }
        });
        long before = generation();

        gateway.disconnect();
        assertEquals(before + 1, generation(), "disconnect 应作废当前连接");
        // 只留代际这一道防线：把 closed 复位，模拟迟到的 onClose 在下一轮连接之后才到
        writeField("closed", false);

        invokeSocketClosed(before, 1006);
        assertEquals(0, reconnectPlans.get(), "过期连接的断开不得触发重连");
        assertEquals(0, reconnectAttempts(), "过期连接的断开不得累计重连次数");

        invokeSocketClosed(before + 1, 1006);
        assertEquals(1, reconnectPlans.get(), "当前连接的断开应正常排重连");
    }

    /** 读线程收到的坏数据必须就地吞掉，不能把网关线程带崩。 */
    @Test
    void malformedGatewayPayloadIsContained() throws Exception {
        build(5);
        Method handlePayload = GatewayClient.class.getDeclaredMethod("handlePayload", String.class);
        handlePayload.setAccessible(true);

        assertDoesNotThrow(() -> handlePayload.invoke(gateway, "这不是 JSON"));
        assertDoesNotThrow(() -> handlePayload.invoke(gateway, "{\"op\":99999}"));
        assertDoesNotThrow(() -> handlePayload.invoke(gateway, "{\"op\":0}"));
    }

    private long generation() throws Exception {
        return ((java.util.concurrent.atomic.AtomicLong) readField("connectGeneration")).get();
    }

    private int reconnectAttempts() throws Exception {
        return ((java.util.concurrent.atomic.AtomicInteger) readField("reconnectAttempts")).get();
    }

    private Object readField(String name) throws Exception {
        Field field = GatewayClient.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(gateway);
    }

    private void writeField(String name, Object value) throws Exception {
        Field field = GatewayClient.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(gateway, value);
    }

    private void invokeSocketClosed(long connectGenerationValue, int code) throws Exception {
        Method method = GatewayClient.class.getDeclaredMethod("onSocketClosed",
                long.class, int.class, String.class, boolean.class);
        method.setAccessible(true);
        method.invoke(gateway, connectGenerationValue, code, "test", true);
    }
}
