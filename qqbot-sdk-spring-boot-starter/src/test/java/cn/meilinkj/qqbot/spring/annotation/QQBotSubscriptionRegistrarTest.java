package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.event.Decision;
import cn.meilinkj.qqbot.core.event.EventContext;
import cn.meilinkj.qqbot.core.event.QQBotEventHandler;
import cn.meilinkj.qqbot.core.event.QQBotScope;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.core.gateway.Payload;
import cn.meilinkj.qqbot.core.util.JsonUtil;
import cn.meilinkj.qqbot.plugin.QQBotPlugin;
import cn.meilinkj.qqbot.runtime.InMemoryQQBotConfigSource;
import cn.meilinkj.qqbot.runtime.QQBotConfigSource;
import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotDefinition;
import cn.meilinkj.qqbot.runtime.QQBotManager;
import cn.meilinkj.qqbot.spring.QQBotAutoConfiguration;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Connected;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Fatal;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Shutdown;
import cn.meilinkj.qqbot.core.event.message.C2CMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupAtMessageCreateEvent;
import cn.meilinkj.qqbot.core.event.message.GroupMessageCreateEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.aop.framework.ProxyFactory;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 订阅装配测试（2.0）：注解方法、接口 Bean、插件 Bean 三条路径，实例分流、拦截优先、
 * 生命周期分发、非法签名快速失败，以及运行期新增实例的自动补装。
 */
class QQBotSubscriptionRegistrarTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QQBotAutoConfiguration.class))
            // 挂载由测试自己触发，避免依赖 ApplicationRunner 的执行时机
            .withPropertyValues("qqbot.attach-at-startup=false",
                    "qqbot.bots.main.app-id=10001", "qqbot.bots.main.app-secret=secret",
                    "qqbot.bots.main.auto-start=false",
                    "qqbot.bots.backup.app-id=10002", "qqbot.bots.backup.app-secret=secret",
                    "qqbot.bots.backup.auto-start=false");

    /** 装配路径在实例加入管理器时才发生，测试里按需自己挂载配置源。 */
    private static QQBotManager manager(ApplicationContext context) {
        QQBotManager manager = context.getBean(QQBotManager.class);
        if (manager.names().isEmpty()) {
            manager.attach(context.getBean(QQBotConfigSource.class));
        }
        return manager;
    }

    private static QQBot main(ApplicationContext context) {
        return manager(context).get("main");
    }

    private static Payload payload(String eventName) {
        Payload p = new Payload();
        p.setOp(0);
        p.setId("evt-" + eventName);
        p.setS(1L);
        p.setT(eventName);
        p.setD(JsonUtil.mapper().createObjectNode());
        return p;
    }

    @Test
    void annotatedMethodsReceiveDispatchedEvents() throws Exception {
        runner.withUserConfiguration(ProbeConfig.class).run(context -> {
            Probe probe = context.getBean(Probe.class);
            QQBot bot = main(context);

            bot.bus().dispatch(payload("GROUP_AT_MESSAGE_CREATE"));
            assertThat(probe.atLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.atEvent.getEventType()).isEqualTo("GROUP_AT_MESSAGE_CREATE");
            assertThat(probe.atEvent.bot()).isSameAs(bot);

            bot.bus().dispatch(payload("C2C_MESSAGE_CREATE"));
            bot.bus().dispatch(payload("GROUP_MESSAGE_CREATE"));
            assertThat(probe.multiLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.multi).containsExactlyInAnyOrder("C2C_MESSAGE_CREATE", "GROUP_MESSAGE_CREATE");

            // 显式订阅基类 BotEvent 即收全部事件，含未建模事件的 GenericEvent 路径
            bot.bus().dispatch(payload("SOME_FUTURE_EVENT"));
            assertThat(probe.unknownLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.all).contains("SOME_FUTURE_EVENT", "GROUP_AT_MESSAGE_CREATE",
                    "C2C_MESSAGE_CREATE", "GROUP_MESSAGE_CREATE");
        });
    }

    @Test
    void earlierInterceptorStopsLaterListener() throws Exception {
        runner.withUserConfiguration(GuardConfig.class).run(context -> {
            BlacklistGuard guard = context.getBean(BlacklistGuard.class);
            CheckIn checkIn = context.getBean(CheckIn.class);
            QQBot bot = main(context);

            assertThat(bot.plugins().find("blacklistGuard")).isPresent();
            assertThat(bot.plugins().find("checkIn")).isPresent();

            bot.bus().dispatch(payload("GROUP_MESSAGE_CREATE"));
            assertThat(checkIn.hits.await(300, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(checkIn.count.get()).isZero();

            guard.blocked = false;
            bot.bus().dispatch(payload("GROUP_MESSAGE_CREATE"));
            assertThat(checkIn.hits.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(checkIn.count.get()).isEqualTo(1);
        });
    }

    @Test
    void interfaceBeanAndPluginBeanAreInstalledAsPlugins() throws Exception {
        runner.withUserConfiguration(MixedConfig.class).run(context -> {
            QQBot bot = main(context);
            Mixed mixed = context.getBean(Mixed.class);

            assertThat(bot.plugins().find("greeter")).isPresent();

            bot.bus().dispatch(payload("C2C_MESSAGE_CREATE"));
            assertThat(mixed.handlerLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(mixed.rawLatch.await(2, TimeUnit.SECONDS)).isTrue();
        });
    }

    @Test
    void botsAttributeRoutesToNamedInstanceOnly() throws Exception {
        runner.withUserConfiguration(ProbeConfig.class).run(context -> {
            QQBotManager manager = manager(context);
            Probe probe = context.getBean(Probe.class);
            QQBot backup = manager.get("backup");

            backup.bus().dispatch(payload("GROUP_AT_MESSAGE_CREATE"));
            assertThat(probe.onlyMainLatch.await(300, TimeUnit.MILLISECONDS)).isFalse();
            // 未写 bots 的订阅仍然装到备机
            assertThat(probe.atLatch.await(2, TimeUnit.SECONDS)).isTrue();

            manager.get("main").bus().dispatch(payload("GROUP_AT_MESSAGE_CREATE"));
            assertThat(probe.onlyMainLatch.await(2, TimeUnit.SECONDS)).isTrue();
            // 订阅按 Bean 合成插件：两个实例都装了 probe，只有 main 装了 bots="main" 的那条
            assertThat(backup.plugins().find("probe")).isPresent();
            assertThat(backup.bus().handles()).hasSizeLessThan(manager.get("main").bus().handles().size());
        });
    }

    @Test
    void instanceAddedAtRuntimeGetsSubscriptions() throws Exception {
        runner.withUserConfiguration(ProbeConfig.class).run(context -> {
            QQBotManager manager = context.getBean(QQBotManager.class);
            InMemoryQQBotConfigSource source = new InMemoryQQBotConfigSource(List.of(definition("main")));
            manager.attach(source);
            assertThat(manager.names()).containsExactly("main");

            source.put(definition("late"));
            assertThat(manager.names()).containsExactly("main", "late");

            QQBot late = manager.get("late");
            assertThat(late.plugins().find("probe")).isPresent();
            Probe probe = context.getBean(Probe.class);
            late.bus().dispatch(payload("C2C_MESSAGE_CREATE"));
            late.bus().dispatch(payload("GROUP_MESSAGE_CREATE"));
            assertThat(probe.multiLatch.await(2, TimeUnit.SECONDS)).isTrue();
        });
    }

    @Test
    void lifecycleAnnotatedMethodsReceiveCallbacks() throws Exception {
        runner.withUserConfiguration(ProbeConfig.class).run(context -> {
            Probe probe = context.getBean(Probe.class);
            // 实例自带一个状态监听（QQBot 内部），装配器为注解方法再加一个适配器
            List<GatewayLifecycleListener> listeners =
                    lifecycleListenersOf(main(context).client());
            assertThat(listeners).hasSize(2);
            GatewayLifecycleListener annotated = listeners.stream()
                    .filter(l -> l.getClass().getName().contains("LifecycleAdapter"))
                    .findFirst()
                    .orElseThrow();

            annotated.onFatal(4014, "token invalid");
            annotated.onShutdown();
            annotated.onConnected("session-1", false);
            assertThat(probe.lifecycleLatch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(probe.lifecycle).hasSize(3);
            assertThat(probe.lifecycle).anyMatch(e -> e instanceof Fatal f && f.code() == 4014);
            assertThat(probe.lifecycle).anyMatch(e -> e instanceof Shutdown);
            assertThat(probe.lifecycle)
                    .anyMatch(e -> e instanceof Connected c && "session-1".equals(c.sessionId()));
        });
    }

    @Test
    void invalidSignatureFailsFast() {
        runner.withUserConfiguration(BadParamCountConfig.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasMessageContaining("订阅方法参数须为 (事件) 或 (事件, EventContext)");
        });
    }

    @Test
    void valueMustBeAssignableToParameter() {
        runner.withUserConfiguration(MismatchedValueConfig.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("无法赋给方法参数类型");
        });
    }

    @Test
    void botEventHandlerParamMustBeExplicitlyTyped() {
        runner.withUserConfiguration(RawBotEventConfig.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("必须显式指定事件类型");
        });
    }

    @Test
    void contextCarriesAttributesAcrossInterceptorAndListener() throws Exception {
        runner.withUserConfiguration(HandoffConfig.class).run(context -> {
            QQBot bot = main(context);
            Handoff handoff = context.getBean(Handoff.class);

            bot.bus().dispatch(payload("GROUP_MESSAGE_CREATE"));
            assertThat(handoff.latch.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(handoff.seen).isEqualTo("from-interceptor");
        });
    }

    @Test
    void passiveInstanceDropsBusinessEvents() throws Exception {
        runner.withPropertyValues("qqbot.bots.backup.passive=true")
                .withUserConfiguration(ProbeConfig.class)
                .run(context -> {
                    QQBot backup = manager(context).get("backup");
                    Probe probe = context.getBean(Probe.class);
                    long before = backup.bus().stats().submitted();

                    backup.bus().dispatch(payload("GROUP_AT_MESSAGE_CREATE"));

                    assertThat(probe.atLatch.await(200, TimeUnit.MILLISECONDS)).isFalse();
                    assertThat(backup.bus().stats().submitted()).isEqualTo(before + 1);
                    assertThat(backup.bus().stats().passiveDropped()).isEqualTo(1);
                    assertThat(backup.bus().stats().blocked()).isZero();
                });
    }

    @Test
    void unknownBotsNameOnlyWarnsByDefault() {
        runner.withUserConfiguration(TypoBotsConfig.class).run(context -> {
            assertThat(context).hasNotFailed();
            QQBotManager manager = manager(context);
            // 名字写错的订阅一条都不匹配：不装空插件，describe() 里不会出现 handles=0 的误导项
            assertThat(manager.get("main").plugins().find("typoProbe")).isEmpty();
            assertThat(manager.get("backup").plugins().find("typoProbe")).isEmpty();
            // 默认只核对告警，不阻断启动
            context.getBean(QQBotSubscriptionRegistrar.class).validateDeclaredBots(manager.names(), false);
        });
    }

    @Test
    void unknownBotsNameFailsStartupWhenSwitchIsOn() {
        runner.withUserConfiguration(TypoBotsConfig.class).run(context -> {
            QQBotManager manager = manager(context);
            QQBotSubscriptionRegistrar registrar = context.getBean(QQBotSubscriptionRegistrar.class);

            assertThatThrownBy(() -> registrar.validateDeclaredBots(manager.names(), true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("订阅声明的机器人实例不存在")
                    .hasMessageContaining("typoProbe")
                    .hasMessageContaining("mian")
                    .hasMessageContaining("main,backup")
                    .hasMessageContaining("qqbot.fail-on-unknown-bots=true");
        });
    }

    @Test
    void matchingBotsNamePassesValidation() {
        runner.withUserConfiguration(ProbeConfig.class).run(context -> {
            QQBotManager manager = manager(context);

            context.getBean(QQBotSubscriptionRegistrar.class).validateDeclaredBots(manager.names(), true);

            assertThat(manager.get("main").plugins().find("probe")).isPresent();
        });
    }

    @Test
    void unrelatedPrototypeBeanDoesNotBlockStartup() {
        runner.withUserConfiguration(PrototypeConfig.class).run(context -> {
            assertThat(context).hasNotFailed();
            // 无关的 prototype Bean 不该因为装了 starter 就被要求成 singleton
            assertThat(context).hasSingleBean(Probe.class);
            assertThat(main(context).plugins().find("probe")).isPresent();
        });
    }

    @Test
    void subscriptionBeanBehindJdkProxyIsStillInstalled() throws Exception {
        runner.withUserConfiguration(ProxiedListenerConfig.class).run(context -> {
            assertThat(context).hasNotFailed();
            QQBot bot = main(context);
            assertThat(bot.plugins().find("proxiedListener"))
                    .as("JDK 代理后的注解留在实现类上，装配不能因此漏掉")
                    .isPresent();

            bot.bus().dispatch(payload("GROUP_AT_MESSAGE_CREATE"));
            assertThat(ProxiedListener.latch.await(2, TimeUnit.SECONDS)).isTrue();
        });
    }

    @Test
    void customRegistrarBeanReplacesTheAutoConfiguredOne() {
        runner.withUserConfiguration(CustomRegistrarConfig.class).run(context -> {
            assertThat(context).hasSingleBean(QQBotSubscriptionRegistrar.class);
            assertThat(context.getBean(QQBotSubscriptionRegistrar.class)).isInstanceOf(CustomRegistrar.class);
        });
    }

    /** 用户自带装配器时自动装配让位（订阅由用户自己负责）。 */
    static class CustomRegistrar extends QQBotSubscriptionRegistrar {
        CustomRegistrar(ObjectProvider<QQBotManager> managerProvider) {
            super(managerProvider);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomRegistrarConfig {

        @Bean
        QQBotSubscriptionRegistrar customRegistrar(ObjectProvider<QQBotManager> managerProvider) {
            return new CustomRegistrar(managerProvider);
        }
    }

    private static QQBotDefinition definition(String name) {
        return QQBotDefinition.builder(name, QQBotConfig.builder("app-" + name, "secret").build())
                .autoStart(false)
                .build();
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

    // ---------------------------------------------------------------- 探针

    @Configuration(proxyBeanMethods = false)
    static class ProbeConfig {

        @Bean
        Probe probe() {
            return new Probe();
        }
    }

    static class Probe {

        final CountDownLatch atLatch = new CountDownLatch(1);
        final CountDownLatch onlyMainLatch = new CountDownLatch(1);
        final CountDownLatch multiLatch = new CountDownLatch(2);
        final CountDownLatch unknownLatch = new CountDownLatch(1);
        final CountDownLatch lifecycleLatch = new CountDownLatch(3);
        final List<String> multi = Collections.synchronizedList(new ArrayList<>());
        final List<String> all = Collections.synchronizedList(new ArrayList<>());
        final List<GatewayLifecycleEvent> lifecycle = Collections.synchronizedList(new ArrayList<>());
        volatile GroupAtMessageCreateEvent atEvent;

        @QQBotListener
        public void onAt(GroupAtMessageCreateEvent event) {
            atEvent = event;
            atLatch.countDown();
        }

        @QQBotListener(value = GroupAtMessageCreateEvent.class, bots = "main")
        public void onMainOnly(GroupAtMessageCreateEvent event) {
            onlyMainLatch.countDown();
        }

        @QQBotListener({C2CMessageCreateEvent.class, GroupMessageCreateEvent.class})
        public void onMulti(BotEvent event) {
            multi.add(event.getEventType());
            multiLatch.countDown();
        }

        @QQBotListener(BotEvent.class)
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

    @Configuration(proxyBeanMethods = false)
    static class GuardConfig {

        @Bean
        BlacklistGuard blacklistGuard() {
            return new BlacklistGuard();
        }

        @Bean
        CheckIn checkIn() {
            return new CheckIn();
        }
    }

    /** 黑名单插件：Bean 级 {@code @Order} 决定它在签到插件之前判定。 */
    @Order(10)
    static class BlacklistGuard {

        volatile boolean blocked = true;

        @QQBotInterceptor(value = GroupMessageCreateEvent.class, failClosed = true)
        public Decision check(GroupMessageCreateEvent event) {
            return blocked ? Decision.block("黑名单成员") : Decision.proceed();
        }
    }

    @Order(100)
    static class CheckIn {

        final CountDownLatch hits = new CountDownLatch(1);
        final AtomicInteger count = new AtomicInteger();

        @QQBotListener(GroupMessageCreateEvent.class)
        public void onGroupMessage(GroupMessageCreateEvent event) {
            count.incrementAndGet();
            hits.countDown();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MixedConfig {

        @Bean
        Mixed mixed() {
            return new Mixed();
        }

        @Bean
        C2cHandler c2cHandler(Mixed mixed) {
            return new C2cHandler(mixed);
        }

        @Bean
        GreeterPlugin greeter(Mixed mixed) {
            return new GreeterPlugin(mixed);
        }
    }

    static class Mixed {

        final CountDownLatch handlerLatch = new CountDownLatch(1);
        final CountDownLatch rawLatch = new CountDownLatch(1);
    }

    /** 接口式登记：泛型参数即事件类型，由装配器解析。 */
    static class C2cHandler implements QQBotEventHandler<C2CMessageCreateEvent> {

        private final Mixed mixed;

        C2cHandler(Mixed mixed) {
            this.mixed = mixed;
        }

        @Override
        public void onEvent(C2CMessageCreateEvent event) {
            mixed.handlerLatch.countDown();
        }
    }

    /** 插件式登记：原始事件名回调，验证 {@code QQBotPlugin} Bean 原样安装。 */
    static class GreeterPlugin implements QQBotPlugin {

        private final Mixed mixed;

        GreeterPlugin(Mixed mixed) {
            this.mixed = mixed;
        }

        @Override
        public String id() {
            return "greeter";
        }

        @Override
        public void bind(QQBotScope scope) {
            scope.onRaw("C2C_MESSAGE_CREATE", node -> mixed.rawLatch.countDown());
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class HandoffConfig {

        @Bean
        Handoff handoff() {
            return new Handoff();
        }
    }

    /** 拦截器写属性、处理器读属性：验证 {@code EventContext} 是同一条事件的属性本。 */
    @Order(10)
    static class Handoff {

        final CountDownLatch latch = new CountDownLatch(1);
        volatile String seen;

        @QQBotInterceptor(GroupMessageCreateEvent.class)
        public Decision stamp(GroupMessageCreateEvent event, EventContext ctx) {
            ctx.put("note", "from-interceptor");
            return Decision.proceed();
        }

        @QQBotListener(GroupMessageCreateEvent.class)
        public void onGroupMessage(GroupMessageCreateEvent event, EventContext ctx) {
            seen = ctx.get("note");
            latch.countDown();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class BadParamCountConfig {

        @Bean
        BadParamCount bad() {
            return new BadParamCount();
        }
    }

    static class BadParamCount {

        @QQBotListener
        public void bad(GroupAtMessageCreateEvent a, String b) {
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MismatchedValueConfig {

        @Bean
        MismatchedValue bad() {
            return new MismatchedValue();
        }
    }

    static class MismatchedValue {

        @QQBotListener(C2CMessageCreateEvent.class)
        public void bad(GroupAtMessageCreateEvent event) {
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class RawBotEventConfig {

        @Bean
        RawBotEvent bad() {
            return new RawBotEvent();
        }
    }

    static class RawBotEvent {

        @QQBotListener
        public void bad(BotEvent event) {
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class TypoBotsConfig {

        @Bean
        TypoProbe typoProbe() {
            return new TypoProbe();
        }
    }

    /** {@code bots} 写成了不存在的实例名（mian），挂载后才核对得出来。 */
    static class TypoProbe {

        @QQBotListener(value = GroupAtMessageCreateEvent.class, bots = "mian")
        public void onAt(GroupAtMessageCreateEvent event) {
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class PrototypeConfig {

        @Bean
        Probe probe() {
            return new Probe();
        }

        @Bean
        @org.springframework.context.annotation.Scope("prototype")
        PlainService plainService() {
            return new PlainService();
        }
    }

    /** 与 QQBot 无关的普通 Bean：故意声明成 prototype，用来确认扫描不会误伤。 */
    static class PlainService {

        public String hello() {
            return "hello";
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ProxiedListenerConfig {

        @Bean
        ListenerContract proxiedListener() {
            ProxyFactory factory = new ProxyFactory(new ProxiedListener());
            factory.setInterfaces(ListenerContract.class);
            factory.addAdvice((org.aopalliance.intercept.MethodInterceptor) invocation -> invocation.proceed());
            return (ListenerContract) factory.getProxy();
        }
    }

    interface ListenerContract {

        void onAt(GroupAtMessageCreateEvent event);
    }

    /** 被 JDK 动态代理包住的订阅 Bean：注解只在实现类上。 */
    static class ProxiedListener implements ListenerContract {

        static final CountDownLatch latch = new CountDownLatch(1);

        @Override
        @QQBotListener(GroupAtMessageCreateEvent.class)
        public void onAt(GroupAtMessageCreateEvent event) {
            latch.countDown();
        }
    }
}
