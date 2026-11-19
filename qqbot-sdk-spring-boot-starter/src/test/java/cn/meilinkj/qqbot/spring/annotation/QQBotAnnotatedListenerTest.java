package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.event.EventDispatcher;
import cn.meilinkj.qqbot.core.event.message.C2CMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupMessageCreateEvent;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.core.gateway.Payload;
import cn.meilinkj.qqbot.core.util.JsonUtil;
import cn.meilinkj.qqbot.spring.QQBotAutoConfiguration;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Connected;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Fatal;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Shutdown;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 注解式事件订阅测试：类型推断、多类型订阅、全事件接收、生命周期分发、代理类、非法签名快速失败。
 */
class QQBotAnnotatedListenerTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QQBotAutoConfiguration.class))
            .withPropertyValues("qqbot.app-id=10001", "qqbot.app-secret=secret", "qqbot.auto-start=false");

    @Configuration(proxyBeanMethods = false)
    static class ProbeConfig {

        @Bean
        Probe probe() {
            return new Probe();
        }
    }

    static class Probe {

        final CountDownLatch atLatch = new CountDownLatch(1);
        final CountDownLatch multiLatch = new CountDownLatch(2);
        final CountDownLatch unknownLatch = new CountDownLatch(1);
        final CountDownLatch lifecycleLatch = new CountDownLatch(3);
        final List<String> multi = Collections.synchronizedList(new ArrayList<>());
        final List<String> all = Collections.synchronizedList(new ArrayList<>());
        final List<GatewayLifecycleEvent> lifecycle = Collections.synchronizedList(new ArrayList<>());
        volatile GroupAtMessageCreateEvent atEvent;

        @QQBotEvent
        public void onAt(GroupAtMessageCreateEvent event) {
            atEvent = event;
            atLatch.countDown();
        }

        @QQBotEvent({C2CMessageCreateEvent.class, GroupMessageCreateEvent.class})
        public void onMulti(BotEvent event) {
            multi.add(event.getEventType());
            multiLatch.countDown();
        }

        @QQBotEvent
        public void onEvery(BotEvent event) {
            all.add(event.getEventType());
            if ("SOME_FUTURE_EVENT".equals(event.getEventType())) {
                unknownLatch.countDown();
            }
        }

        @QQBotLifecycle({Fatal.class, Shutdown.class})
        public void onStopped(GatewayLifecycleEvent event) {
            lifecycle.add(event);
            lifecycleLatch.countDown();
        }

        @QQBotLifecycle
        public void onReady(Connected connected) {
            lifecycle.add(connected);
            lifecycleLatch.countDown();
        }
    }

    /** CGLIB 代理配置类自身带注解方法，验证 getUserClass 剥代理后仍可扫描。 */
    @Configuration
    static class ProbedConfig {

        final CountDownLatch latch = new CountDownLatch(1);

        @QQBotEvent
        public void onC2C(C2CMessageCreateEvent event) {
            latch.countDown();
        }
    }

    private static EventDispatcher dispatcherOf(QQBotClient client) throws Exception {
        Field field = QQBotClient.class.getDeclaredField("dispatcher");
        field.setAccessible(true);
        return (EventDispatcher) field.get(client);
    }

    @SuppressWarnings("unchecked")
    private static List<GatewayLifecycleListener> lifecycleListenersOf(QQBotClient client) throws Exception {
        Field gatewayField = QQBotClient.class.getDeclaredField("gateway");
        gatewayField.setAccessible(true);
        Object gateway = gatewayField.get(client);
        Field listField = gateway.getClass().getDeclaredField("lifecycleListeners");
        listField.setAccessible(true);
        return (List<GatewayLifecycleListener>) listField.get(gateway);
    }

    private static Payload payload(String eventName) {
        Payload p = new Payload();
        p.setId("evt-" + eventName);
        p.setS(1L);
        p.setT(eventName);
        p.setD(JsonUtil.mapper().createObjectNode());
        return p;
    }

    @Test
    void annotatedMethodsReceiveDispatchedEvents() throws Exception {
        runner.withUserConfiguration(ProbeConfig.class).run(context -> {
            assertThat(context).hasSingleBean(QQBotClient.class);
            Probe probe = context.getBean(Probe.class);
            EventDispatcher dispatcher = dispatcherOf(context.getBean(QQBotClient.class));

            dispatcher.dispatch(payload("GROUP_AT_MESSAGE_CREATE"));
            assertThat(probe.atLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.atEvent.getEventType()).isEqualTo("GROUP_AT_MESSAGE_CREATE");

            dispatcher.dispatch(payload("C2C_MESSAGE_CREATE"));
            dispatcher.dispatch(payload("GROUP_MESSAGE_CREATE"));
            assertThat(probe.multiLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.multi).containsExactlyInAnyOrder("C2C_MESSAGE_CREATE", "GROUP_MESSAGE_CREATE");

            // 参数为 BotEvent 收全部事件，含未建模事件的 GenericEvent 路径
            dispatcher.dispatch(payload("SOME_FUTURE_EVENT"));
            assertThat(probe.unknownLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.all).contains("SOME_FUTURE_EVENT", "GROUP_AT_MESSAGE_CREATE",
                    "C2C_MESSAGE_CREATE", "GROUP_MESSAGE_CREATE");
        });
    }

    @Test
    void lifecycleAnnotatedMethodsReceiveCallbacks() throws Exception {
        runner.withUserConfiguration(ProbeConfig.class).run(context -> {
            Probe probe = context.getBean(Probe.class);
            List<GatewayLifecycleListener> listeners =
                    lifecycleListenersOf(context.getBean(QQBotClient.class));
            // 接口式 Bean 未配置，仅有注解适配器一个注册项
            assertThat(listeners).hasSize(1);

            listeners.get(0).onFatal(4014, "token invalid");
            listeners.get(0).onShutdown();
            listeners.get(0).onConnected("session-1", false);
            assertThat(probe.lifecycleLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.lifecycle).hasSize(3);
            assertThat(probe.lifecycle).anyMatch(e -> e instanceof Fatal f && f.code() == 4014);
            assertThat(probe.lifecycle).anyMatch(e -> e instanceof Shutdown);
            assertThat(probe.lifecycle).anyMatch(e -> e instanceof Connected c && "session-1".equals(c.sessionId()));
        });
    }

    @Test
    void scansCglibProxiedConfigurationClass() throws Exception {
        runner.withUserConfiguration(ProbedConfig.class).run(context -> {
            ProbedConfig config = context.getBean(ProbedConfig.class);
            EventDispatcher dispatcher = dispatcherOf(context.getBean(QQBotClient.class));
            dispatcher.dispatch(payload("C2C_MESSAGE_CREATE"));
            assertThat(config.latch.await(2, TimeUnit.SECONDS)).isTrue();
        });
    }

    @Test
    void invalidSignatureFailsFast() {
        runner.withUserConfiguration(BadParamCountConfig.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasMessageContaining("必须且只能有一个事件参数");
        });
    }

    @Test
    void valueMustBeAssignableToParameter() {
        runner.withUserConfiguration(MismatchedValueConfig.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasMessageContaining("无法赋给方法参数类型");
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class BadParamCountConfig {

        @Bean
        BadParamCountListener bad() {
            return new BadParamCountListener();
        }
    }

    static class BadParamCountListener {

        @QQBotEvent
        public void bad(GroupAtMessageCreateEvent a, String b) {
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MismatchedValueConfig {

        @Bean
        MismatchedValueListener bad() {
            return new MismatchedValueListener();
        }
    }

    static class MismatchedValueListener {

        @QQBotEvent(C2CMessageCreateEvent.class)
        public void bad(GroupAtMessageCreateEvent event) {
        }
    }
}
