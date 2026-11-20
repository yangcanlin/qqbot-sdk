package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.event.Decision;
import cn.meilinkj.qqbot.core.event.EventContext;
import cn.meilinkj.qqbot.core.event.QQBotEventInterceptor;
import cn.meilinkj.qqbot.core.event.QQBotEventHandler;
import cn.meilinkj.qqbot.core.event.QQBotInterceptorBuilder;
import cn.meilinkj.qqbot.core.event.QQBotListenerBuilder;
import cn.meilinkj.qqbot.core.event.QQBotScope;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.plugin.QQBotPlugin;
import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotManager;
import cn.meilinkj.qqbot.runtime.QQBotManagerListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.Ordered;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.core.annotation.Order;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 注解与接口式订阅的装配器（2.0+）：把容器里的 Bean 变成插件装到匹配的机器人实例上。
 *
 * <p>三条入口共用插件内核：</p>
 * <ul>
 *   <li>方法注解 {@link QQBotListener} / {@link QQBotInterceptor} / {@link QQBotLifecycle}</li>
 *   <li>接口实现 {@code QQBotEventHandler<事件>} / {@code QQBotEventInterceptor<事件>}，事件类型由泛型参数解析</li>
 *   <li>{@link QQBotPlugin} Bean，原样安装（订阅范围由插件自己的 bind 决定）</li>
 * </ul>
 *
 * <p>一个 Bean 的注解登记合成一个插件，id 为 Bean 名、顺序取 Bean 的 {@code @Order}
 * （方法上写了 {@code order} 则以方法为准），于是可以按功能整体停用：
 * {@code bot.plugins().disable("checkInService")}。</p>
 *
 * <p>装配时机是 {@code afterSingletonsInstantiated}，早于配置源挂载；此后动态新增的实例由
 * {@link QQBotManagerListener} 自动补装。方法非 public、Bean 非 singleton、参数或返回类型
 * 不合法都在启动阶段直接报错。</p>
 */
public class QQBotSubscriptionRegistrar implements SmartInitializingSingleton, ApplicationContextAware {

    /** 注解里未指定 order 的标记值，表示继承 Bean 的 @Order。 */
    private static final int ORDER_UNSET = Integer.MIN_VALUE;

    private static final Logger log = LoggerFactory.getLogger(QQBotSubscriptionRegistrar.class);

    private final ObjectProvider<QQBotManager> managerProvider;
    private ApplicationContext applicationContext;
    /** 扫描到的订阅清单，配置源挂载后用它核对 {@code bots} 实例名。 */
    private volatile List<BeanSubscription> subscriptions = List.of();

    public QQBotSubscriptionRegistrar(ObjectProvider<QQBotManager> managerProvider) {
        this.managerProvider = managerProvider;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        QQBotManager manager = managerProvider.getIfAvailable();
        if (manager == null) {
            return;
        }
        ConfigurableListableBeanFactory beanFactory =
                (ConfigurableListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();
        List<BeanSubscription> found = scan(beanFactory);
        if (found.isEmpty()) {
            return;
        }
        this.subscriptions = List.copyOf(found);
        manager.bots().forEach(bot -> apply(bot, found));
        manager.addListener(new QQBotManagerListener() {
            @Override
            public void onBotAdded(QQBot bot) {
                apply(bot, found);
            }
        });
        log.info("QQBot 订阅装配完成：{} 个 Bean、{} 处订阅，当前 {} 台实例（后续新增实例自动补装）",
                found.size(), found.stream().mapToInt(BeanSubscription::count).sum(),
                manager.bots().size());
    }

    /**
     * 校验注解里显式写明的 {@code bots} 实例名（配置源挂载完成后调用一次）。
     *
     * <p>装配发生在实例创建之前，运行期又允许动态新增实例，所以不能在扫描阶段判定"这个名字不存在"
     * 就报错——那会把合法的"先写订阅、后加实例"一起误伤。这里等到实例清单确定之后再核对：
     * 写了却谁都不匹配的名字，多半是拼错，静默放过等于这条订阅根本不存在。</p>
     *
     * @param knownNames    当前已知实例名（已挂载的实例 ∪ 配置源里的定义名）
     * @param failOnUnknown true 时未命中直接抛异常阻断启动，默认只告警
     */
    public void validateDeclaredBots(Collection<String> knownNames, boolean failOnUnknown) {
        Set<String> known = new LinkedHashSet<>(knownNames);
        Map<String, Set<String>> unknownByBean = new LinkedHashMap<>();
        for (BeanSubscription subscription : subscriptions) {
            Set<String> declared = subscription.declaredBots();
            declared.stream().filter(name -> !known.contains(name))
                    .forEach(name -> unknownByBean.computeIfAbsent(subscription.beanName,
                            k -> new LinkedHashSet<>()).add(name));
        }
        if (unknownByBean.isEmpty()) {
            return;
        }
        String detail = unknownByBean.entrySet().stream()
                .map(e -> e.getKey() + " 写了 bots=\"" + String.join(",", e.getValue()) + "\"")
                .collect(Collectors.joining("；"));
        String message = "订阅声明的机器人实例不存在：" + detail + "（当前已知实例："
                + (known.isEmpty() ? "无" : String.join(",", known)) + "）";
        if (failOnUnknown) {
            throw new IllegalStateException(message + "，qqbot.fail-on-unknown-bots=true");
        }
        log.warn("{}：该订阅不会收到任何事件，请检查实例名或改为不写 bots", message);
    }

    // ---------------------------------------------------------------- 扫描

    private List<BeanSubscription> scan(ConfigurableListableBeanFactory beanFactory) {
        Map<String, Class<?>> targetTypes = new LinkedHashMap<>();
        for (String beanName : beanFactory.getBeanDefinitionNames()) {
            Class<?> type = beanFactory.getType(beanName);
            if (type == null || type == QQBotSubscriptionRegistrar.class) {
                continue;
            }
            targetTypes.put(beanName, targetClassOf(beanFactory, beanName, type));
        }
        List<String> ordered = new ArrayList<>(targetTypes.keySet());
        ordered.sort(Comparator.comparingInt(name -> orderOf(targetTypes.get(name))));
        List<BeanSubscription> result = new ArrayList<>();
        for (String beanName : ordered) {
            BeanSubscription subscription = inspectBean(beanName, targetTypes.get(beanName));
            if (subscription != null) {
                // 只校验真正带订阅的 Bean：无关的 prototype Bean 不应该因为装了 starter 就阻断启动
                checkSingleton(beanFactory, beanName);
                result.add(subscription);
            }
        }
        return result;
    }

    /**
     * 取 Bean 背后真正写注解的类：JDK 动态代理把方法暴露成接口方法，注解留在实现类上，
     * 只看代理类或只剥 CGLIB 都会让这些订阅静默不装配。
     */
    private static Class<?> targetClassOf(ConfigurableListableBeanFactory beanFactory,
                                          String beanName, Class<?> type) {
        if (beanFactory.containsSingleton(beanName)) {
            Class<?> ultimate = AopProxyUtils.ultimateTargetClass(beanFactory.getSingleton(beanName));
            if (ultimate != null) {
                return ultimate;
            }
        }
        return ClassUtils.getUserClass(type);
    }

    private BeanSubscription inspectBean(String beanName, Class<?> userType) {
        if (QQBotPlugin.class.isAssignableFrom(userType) && !Modifier.isAbstract(userType.getModifiers())) {
            return BeanSubscription.ofPlugin(beanName);
        }
        List<ListenerEntry> listeners = new ArrayList<>();
        List<InterceptorEntry> interceptors = new ArrayList<>();
        List<LifecycleEntry> lifecycles = new ArrayList<>();
        collectAnnotatedMethods(beanName, userType, listeners, interceptors, lifecycles);
        collectInterfaceBean(beanName, userType, listeners, interceptors);
        if (listeners.isEmpty() && interceptors.isEmpty() && lifecycles.isEmpty()) {
            return null;
        }
        return new BeanSubscription(beanName, orderOf(userType), listeners, interceptors, lifecycles, false);
    }

    private void collectAnnotatedMethods(String beanName, Class<?> userType,
                                         List<ListenerEntry> listeners,
                                         List<InterceptorEntry> interceptors,
                                         List<LifecycleEntry> lifecycles) {
        Map<Method, MethodSpec> specs = MethodIntrospector.selectMethods(userType, this::inspectMethod);
        List<Method> methods = new ArrayList<>(specs.keySet());
        methods.sort(AnnotationAwareOrderComparator.INSTANCE);
        for (Method method : methods) {
            MethodSpec spec = specs.get(method);
            Set<String> bots = Set.of(spec.bots());
            switch (spec.kind()) {
                case LISTENER -> listeners.add(new ListenerEntry(beanName, spec.eventTargets(), spec.order(),
                        spec.byConversation(), bots, listenerFor(beanName, method)));
                case INTERCEPTOR -> interceptors.add(new InterceptorEntry(beanName, spec.eventTargets(), spec.order(),
                        spec.byConversation(), spec.failClosed(), bots, interceptorFor(beanName, method)));
                case LIFECYCLE -> lifecycles.add(new LifecycleEntry(beanName, spec.lifecycleTargets(), bots,
                        lifecycleFor(beanName, method)));
            }
        }
    }

    /** 直接实现 {@code QQBotEventHandler<事件>} / {@code QQBotEventInterceptor<事件>} 的 Bean。 */
    private void collectInterfaceBean(String beanName, Class<?> userType,
                                      List<ListenerEntry> listeners, List<InterceptorEntry> interceptors) {
        if (QQBotEventHandler.class.isAssignableFrom(userType)) {
            listeners.add(new ListenerEntry(beanName, targets(resolveEventType(userType, QQBotEventHandler.class)),
                    ORDER_UNSET, false, Set.of(), interfaceListener(beanName)));
            return;
        }
        if (QQBotEventInterceptor.class.isAssignableFrom(userType)) {
            interceptors.add(new InterceptorEntry(beanName, targets(resolveEventType(userType, QQBotEventInterceptor.class)),
                    ORDER_UNSET, false, false, Set.of(), interfaceInterceptor(beanName)));
        }
    }

    private static Class<?> resolveEventType(Class<?> userType, Class<?> contract) {
        Class<?> resolved = ResolvableType.forClass(userType).as(contract).getGeneric(0).resolve();
        if (resolved == null || !BotEvent.class.isAssignableFrom(resolved)) {
            throw new IllegalStateException(userType.getName() + " 实现 " + contract.getSimpleName()
                    + " 时必须用具体事件类型作泛型参数，当前为 " + resolved);
        }
        return resolved;
    }

    private MethodSpec inspectMethod(Method method) {
        QQBotListener listenerAnn = AnnotatedElementUtils.findMergedAnnotation(method, QQBotListener.class);
        QQBotInterceptor interceptorAnn = AnnotatedElementUtils.findMergedAnnotation(method, QQBotInterceptor.class);
        QQBotLifecycle lifecycleAnn = AnnotatedElementUtils.findMergedAnnotation(method, QQBotLifecycle.class);
        int count = (listenerAnn == null ? 0 : 1) + (interceptorAnn == null ? 0 : 1) + (lifecycleAnn == null ? 0 : 1);
        if (count > 1) {
            throw new IllegalStateException("@QQBotListener/@QQBotInterceptor/@QQBotLifecycle 不能同时标注同一方法: " + method);
        }
        if (count == 0) {
            return null;
        }
        checkPublic(method);
        if (listenerAnn != null) {
            checkReturnType(method, void.class, "@QQBotListener");
            return MethodSpec.listener(eventTargets(method, listenerAnn.value()), listenerAnn.bots(),
                    listenerAnn.order(), listenerAnn.byConversation());
        }
        if (interceptorAnn != null) {
            checkReturnType(method, Decision.class, "@QQBotInterceptor");
            return MethodSpec.interceptor(eventTargets(method, interceptorAnn.value()), interceptorAnn.bots(),
                    interceptorAnn.order(), interceptorAnn.byConversation(), interceptorAnn.failClosed());
        }
        return MethodSpec.lifecycle(lifecycleTargets(method, lifecycleAnn.value()), lifecycleAnn.bots());
    }

    // ---------------------------------------------------------------- 装配

    private void apply(QQBot bot, List<BeanSubscription> subscriptions) {
        for (BeanSubscription subscription : subscriptions) {
            try {
                subscription.installOn(bot, applicationContext);
            } catch (RuntimeException e) {
                throw new IllegalStateException("装配订阅到机器人 " + bot.name() + " 失败（bean="
                        + subscription.beanName + "）: " + e.getMessage(), e);
            }
        }
    }

    // ---------------------------------------------------------------- 反射适配

    private QQBotEventHandler<BotEvent> listenerFor(String beanName, Method method) {
        boolean withContext = method.getParameterCount() == 2;
        if (!withContext) {
            return event -> call(beanName, method, event);
        }
        return new QQBotEventHandler<>() {
            @Override
            public void onEvent(BotEvent event) {
                call(beanName, method, event, null);
            }

            @Override
            public void onEvent(BotEvent event, EventContext ctx) {
                call(beanName, method, event, ctx);
            }
        };
    }

    private QQBotEventInterceptor<BotEvent> interceptorFor(String beanName, Method method) {
        boolean withContext = method.getParameterCount() == 2;
        return (event, ctx) -> asDecision(withContext ? call(beanName, method, event, ctx)
                : call(beanName, method, event));
    }

    private QQBotEventHandler<BotEvent> interfaceListener(String beanName) {
        return new QQBotEventHandler<>() {
            @Override
            public void onEvent(BotEvent event) {
                delegate(beanName, QQBotEventHandler.class).onEvent(event);
            }

            @Override
            public void onEvent(BotEvent event, EventContext ctx) {
                delegate(beanName, QQBotEventHandler.class).onEvent(event, ctx);
            }
        };
    }

    private QQBotEventInterceptor<BotEvent> interfaceInterceptor(String beanName) {
        return new QQBotEventInterceptor<>() {
            @Override
            public Decision preHandle(BotEvent event, EventContext ctx) {
                return delegate(beanName, QQBotEventInterceptor.class).preHandle(event, ctx);
            }

            @Override
            public void after(BotEvent event, EventContext ctx) {
                delegate(beanName, QQBotEventInterceptor.class).after(event, ctx);
            }

            @Override
            public boolean failClosed() {
                return delegate(beanName, QQBotEventInterceptor.class).failClosed();
            }
        };
    }

    @SuppressWarnings("unchecked")
    private <T> T delegate(String beanName, Class<T> contract) {
        return (T) applicationContext.getBean(beanName, contract);
    }

    private Decision asDecision(Object result) {
        return result instanceof Decision decision ? decision : Decision.proceed();
    }

    private Object call(String beanName, Method method, Object... args) {
        Object bean = applicationContext.getBean(beanName);
        Method invocable = invocableMethod(bean, method);
        ReflectionUtils.makeAccessible(invocable);
        return ReflectionUtils.invokeMethod(invocable, bean, args);
    }

    /**
     * 被 JDK 代理包住的 Bean 只能接受接口方法：注解留在实现类上，扫描时按实现类解析没问题，
     * 但直接拿实现类的方法去 invoke 代理会抛 {@code IllegalArgumentException}，
     * 于是这条订阅在运行期悄悄失效。所以按方法名与参数在代理类上重新解析一次。
     */
    private static Method invocableMethod(Object bean, Method declared) {
        if (declared.getDeclaringClass().isInstance(bean)) {
            return declared;
        }
        try {
            return bean.getClass().getMethod(declared.getName(), declared.getParameterTypes());
        } catch (NoSuchMethodException e) {
            return declared;
        }
    }

    /** 生成一个生命周期方法调用器：参数按签名决定是否带上来源实例。 */
    private MethodCall lifecycleFor(String beanName, Method method) {
        boolean withBot = method.getParameterCount() == 2;
        return (bot, event) -> call(beanName, method, withBot ? new Object[]{event, bot} : new Object[]{event});
    }

    // ---------------------------------------------------------------- 校验

    private void checkPublic(Method method) {
        if (!Modifier.isPublic(method.getModifiers())) {
            throw new IllegalStateException("QQBot 订阅方法必须是 public: " + method);
        }
    }

    private void checkReturnType(Method method, Class<?> expected, String annotationName) {
        Class<?> actual = method.getReturnType();
        boolean ok = expected.isAssignableFrom(actual) || (expected == void.class && actual == void.class);
        if (!ok) {
            throw new IllegalStateException(annotationName + " 方法返回类型须为 "
                    + expected.getSimpleName() + "，当前为 " + actual.getName() + ": " + method);
        }
    }

    private void checkSingleton(ConfigurableListableBeanFactory beanFactory, String beanName) {
        if (!beanFactory.containsBeanDefinition(beanName)) {
            return;
        }
        BeanDefinition definition = beanFactory.getBeanDefinition(beanName);
        if (!definition.isSingleton()) {
            throw new IllegalStateException("QQBot 订阅 Bean 必须是 singleton，当前 " + beanName + " 作用域为 "
                    + definition.getScope() + "（非单例会导致插件状态分裂）");
        }
    }

    @SuppressWarnings("unchecked")
    private Class<? extends BotEvent>[] eventTargets(Method method, Class<? extends BotEvent>[] declared) {
        Class<?>[] params = method.getParameterTypes();
        boolean withContext = params.length == 2 && params[1] == EventContext.class;
        if (params.length == 0 || (params.length > 1 && !withContext)) {
            throw new IllegalStateException("订阅方法参数须为 (事件) 或 (事件, EventContext): " + method);
        }
        if (!BotEvent.class.isAssignableFrom(params[0])) {
            throw new IllegalStateException("订阅方法第一个参数须为 BotEvent 或其子类型，当前为 "
                    + params[0].getName() + ": " + method);
        }
        if (declared.length == 0 && params[0] == BotEvent.class) {
            throw new IllegalStateException("订阅方法参数为基类 BotEvent 时必须显式指定事件类型: " + method);
        }
        List<Class<? extends BotEvent>> targets = new ArrayList<>();
        if (declared.length == 0) {
            targets.add((Class<? extends BotEvent>) params[0]);
        } else {
            for (Class<? extends BotEvent> candidate : declared) {
                if (!params[0].isAssignableFrom(candidate)) {
                    throw new IllegalStateException("指定的事件类型 " + candidate.getName() + " 无法赋给方法参数类型 "
                            + params[0].getName() + ": " + method);
                }
                if (!targets.contains(candidate)) {
                    targets.add(candidate);
                }
            }
        }
        return targets.toArray(new Class[0]);
    }

    @SuppressWarnings("unchecked")
    private Class<? extends GatewayLifecycleEvent>[] lifecycleTargets(Method method,
                                                                      Class<? extends GatewayLifecycleEvent>[] declared) {
        Class<?>[] params = method.getParameterTypes();
        boolean withBot = params.length == 2 && params[1] == QQBot.class;
        if (params.length == 0 || (params.length > 1 && !withBot)
                || !GatewayLifecycleEvent.class.isAssignableFrom(params[0])) {
            throw new IllegalStateException("@QQBotLifecycle 方法参数须为 (生命周期事件) 或 (生命周期事件, QQBot): "
                    + method);
        }
        List<Class<? extends GatewayLifecycleEvent>> targets = new ArrayList<>();
        if (declared.length == 0) {
            targets.add((Class<? extends GatewayLifecycleEvent>) params[0]);
        } else {
            for (Class<? extends GatewayLifecycleEvent> candidate : declared) {
                if (!params[0].isAssignableFrom(candidate)) {
                    throw new IllegalStateException("指定的生命周期事件类型 " + candidate.getName()
                            + " 无法赋给方法参数类型 " + params[0].getName() + ": " + method);
                }
                if (!targets.contains(candidate)) {
                    targets.add(candidate);
                }
            }
        }
        return targets.toArray(new Class[0]);
    }

    private static Class<? extends BotEvent>[] targets(Class<?> eventType) {
        @SuppressWarnings("unchecked")
        Class<? extends BotEvent>[] cast = (Class<? extends BotEvent>[]) new Class<?>[]{eventType};
        return cast;
    }

    private int orderOf(Class<?> type) {
        if (type == null) {
            return Ordered.LOWEST_PRECEDENCE;
        }
        Order order = AnnotatedElementUtils.findMergedAnnotation(ClassUtils.getUserClass(type), Order.class);
        return order != null ? order.value() : 0;
    }

    // ---------------------------------------------------------------- 数据结构

    private enum Kind {
        LISTENER, INTERCEPTOR, LIFECYCLE
    }

    /** 一个方法的扫描结果（三种形态共用一个载体，未用到的字段保持默认）。 */
    private record MethodSpec(Kind kind, Class<? extends BotEvent>[] eventTargets,
                              Class<? extends GatewayLifecycleEvent>[] lifecycleTargets,
                              String[] bots, int order, boolean byConversation, boolean failClosed) {

        static MethodSpec listener(Class<? extends BotEvent>[] targets, String[] bots, int order,
                                   boolean byConversation) {
            return new MethodSpec(Kind.LISTENER, targets, null, bots, order, byConversation, false);
        }

        static MethodSpec interceptor(Class<? extends BotEvent>[] targets, String[] bots, int order,
                                      boolean byConversation, boolean failClosed) {
            return new MethodSpec(Kind.INTERCEPTOR, targets, null, bots, order, byConversation, failClosed);
        }

        static MethodSpec lifecycle(Class<? extends GatewayLifecycleEvent>[] targets, String[] bots) {
            return new MethodSpec(Kind.LIFECYCLE, null, targets, bots, ORDER_UNSET, false, false);
        }
    }

    /** 一条处理器登记意图。 */
    private record ListenerEntry(String beanName, Class<? extends BotEvent>[] targets, int order,
                                 boolean byConversation, Set<String> bots,
                                 QQBotEventHandler<BotEvent> listener) {

        boolean matches(String botName) {
            return bots.isEmpty() || bots.contains(botName);
        }
    }

    /** 一条拦截器登记意图。 */
    private record InterceptorEntry(String beanName, Class<? extends BotEvent>[] targets, int order,
                                    boolean byConversation, boolean failClosed, Set<String> bots,
                                    QQBotEventInterceptor<BotEvent> interceptor) {

        boolean matches(String botName) {
            return bots.isEmpty() || bots.contains(botName);
        }
    }

    /** 一条生命周期方法登记意图。 */
    private record LifecycleEntry(String beanName, Class<? extends GatewayLifecycleEvent>[] targets,
                                  Set<String> bots, MethodCall call) {

        boolean matches(String botName) {
            return bots.isEmpty() || bots.contains(botName);
        }
    }

    /** 生命周期方法调用器。 */
    @FunctionalInterface
    private interface MethodCall {

        void invoke(QQBot bot, GatewayLifecycleEvent event);
    }

    /** 一个 Bean 的装配结果。 */
    private static final class BeanSubscription {

        private final String beanName;
        private final int defaultOrder;
        private final List<ListenerEntry> listeners;
        private final List<InterceptorEntry> interceptors;
        private final List<LifecycleEntry> lifecycles;
        private final boolean pluginBean;

        private BeanSubscription(String beanName, int defaultOrder, List<ListenerEntry> listeners,
                                 List<InterceptorEntry> interceptors, List<LifecycleEntry> lifecycles,
                                 boolean pluginBean) {
            this.beanName = beanName;
            this.defaultOrder = defaultOrder;
            this.listeners = List.copyOf(listeners);
            this.interceptors = List.copyOf(interceptors);
            this.lifecycles = List.copyOf(lifecycles);
            this.pluginBean = pluginBean;
        }

        static BeanSubscription ofPlugin(String beanName) {
            return new BeanSubscription(beanName, 0, List.of(), List.of(), List.of(), true);
        }

        int count() {
            return listeners.size() + interceptors.size() + lifecycles.size();
        }

        void installOn(QQBot bot, ApplicationContext context) {
            if (pluginBean) {
                bot.plugins().register(context.getBean(beanName, QQBotPlugin.class));
                return;
            }
            // 一条都不匹配这台实例时连插件都不装：describe() 里出现 handles=0 的插件只会误导排查
            boolean hasRegistration = listeners.stream().anyMatch(e -> e.matches(bot.name()))
                    || interceptors.stream().anyMatch(e -> e.matches(bot.name()));
            if (hasRegistration) {
                bot.plugins().register(new AnnotatedPlugin(bot.name()));
            }
            List<LifecycleEntry> matched = lifecycles.stream().filter(entry -> entry.matches(bot.name())).toList();
            if (!matched.isEmpty()) {
                bot.client().onGatewayLifecycle(new LifecycleAdapter(bot, matched));
            }
        }

        /** 注解里显式写明的实例名（{@code bots = "..."}），用于校验有没有写错名字。 */
        Set<String> declaredBots() {
            Set<String> names = new LinkedHashSet<>();
            listeners.forEach(e -> names.addAll(e.bots()));
            interceptors.forEach(e -> names.addAll(e.bots()));
            lifecycles.forEach(e -> names.addAll(e.bots()));
            return names;
        }

        /** 把本 Bean 的注解登记合成一个插件，因此可以按 Bean 名整体停用与卸载。 */
        private final class AnnotatedPlugin implements QQBotPlugin {

            private final String botName;

            private AnnotatedPlugin(String botName) {
                this.botName = botName;
            }

            @Override
            public String id() {
                return beanName;
            }

            @Override
            public int order() {
                return defaultOrder;
            }

            @Override
            public void bind(QQBotScope scope) {
                for (ListenerEntry entry : listeners) {
                    if (entry.matches(botName)) {
                        bindListener(scope, entry);
                    }
                }
                for (InterceptorEntry entry : interceptors) {
                    if (entry.matches(botName)) {
                        bindInterceptor(scope, entry);
                    }
                }
            }

            private void bindListener(QQBotScope scope, ListenerEntry entry) {
                QQBotListenerBuilder<BotEvent> builder = scope.on(entry.targets());
                if (entry.order() != ORDER_UNSET) {
                    builder.order(entry.order());
                }
                if (entry.byConversation()) {
                    builder.partitionByConversation();
                }
                builder.register(entry.listener());
            }

            private void bindInterceptor(QQBotScope scope, InterceptorEntry entry) {
                QQBotInterceptorBuilder<BotEvent> builder = scope.intercept(entry.targets());
                if (entry.order() != ORDER_UNSET) {
                    builder.order(entry.order());
                }
                if (entry.byConversation()) {
                    builder.partitionByConversation();
                }
                builder.failClosed(entry.failClosed());
                builder.register(entry.interceptor());
            }
        }
    }

    /** 一台机器人一条回调：把命中的 {@code @QQBotLifecycle} 方法派发出去。 */
    private static final class LifecycleAdapter implements GatewayLifecycleListener {

        private final QQBot bot;
        private final List<LifecycleEntry> entries;

        private LifecycleAdapter(QQBot bot, List<LifecycleEntry> entries) {
            this.bot = bot;
            this.entries = entries;
        }

        @Override
        public void onConnected(String sessionId, boolean resumed) {
            fire(new GatewayLifecycleEvent.Connected(sessionId, resumed));
        }

        @Override
        public void onReconnecting(int attempt, long delayMs, String mode) {
            fire(new GatewayLifecycleEvent.Reconnecting(attempt, delayMs, mode));
        }

        @Override
        public void onFatal(int code, String message) {
            fire(new GatewayLifecycleEvent.Fatal(code, message));
        }

        @Override
        public void onShutdown() {
            fire(new GatewayLifecycleEvent.Shutdown());
        }

        private void fire(GatewayLifecycleEvent event) {
            for (LifecycleEntry entry : entries) {
                for (Class<? extends GatewayLifecycleEvent> target : entry.targets()) {
                    if (!target.isInstance(event)) {
                        continue;
                    }
                    try {
                        entry.call().invoke(bot, event);
                    } catch (RuntimeException e) {
                        log.error("生命周期监听方法执行异常 bot={} bean={} event={}",
                                bot.name(), entry.beanName(), event.getClass().getSimpleName(), e);
                    }
                    break;
                }
            }
        }
    }
}
