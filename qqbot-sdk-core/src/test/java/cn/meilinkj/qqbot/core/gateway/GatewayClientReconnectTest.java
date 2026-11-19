package cn.meilinkj.qqbot.core.gateway;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.event.EventDispatcher;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * GatewayClient 重连终态测试：凭证永久错误停连、同一错误码熔断、fatal 后显式 start() 重启。
 * 错误码分类依据官方 https://bot.q.qq.com/wiki/develop/api-v2/openapi/error/error.html 公共错误码。
 */
class GatewayClientReconnectTest {

    private MockWebServer server;
    private OkHttpClient httpClient;
    private HttpApiClient http;
    private EventDispatcher dispatcher;
    private GatewayClient gateway;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        httpClient = new OkHttpClient();
    }

    private void build(int sameErrorLimit) {
        QQBotConfig config = QQBotConfig.builder("app-id", "app-secret")
                .baseUrl(server.url("/").toString().replaceAll("/$", ""))
                .reconnectBaseDelayMs(5)
                .reconnectMaxDelayMs(20)
                .reconnectSameErrorLimit(sameErrorLimit)
                .build();
        AccessTokenManager tokenManager = new AccessTokenManager(config, httpClient);
        http = new HttpApiClient(config, tokenManager, httpClient);
        dispatcher = new EventDispatcher(1);
        gateway = new GatewayClient(config, tokenManager, http, dispatcher);
    }

    @AfterEach
    void tearDown() throws IOException {
        if (gateway != null) {
            gateway.shutdown();
        }
        if (dispatcher != null) {
            dispatcher.shutdown();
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
}
