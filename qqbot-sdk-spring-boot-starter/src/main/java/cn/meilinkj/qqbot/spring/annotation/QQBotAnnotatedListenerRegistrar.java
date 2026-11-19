package cn.meilinkj.qqbot.spring.annotation;

import cn.meilinkj.qqbot.api.QQBotClient;
import cn.meilinkj.qqbot.core.event.BotEvent;
import cn.meilinkj.qqbot.core.gateway.GatewayLifecycleListener;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Connected;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Fatal;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Reconnecting;
import cn.meilinkj.qqbot.spring.annotation.GatewayLifecycleEvent.Shutdown;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.core.annotation.Order;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 扫描容器内所有 Bean 的 {@link QQBotEvent} / {@link QQBotLifecycle} 注解方法，
 * 注册到 {@link QQBotClient}（1.2.0+）。
 *
 * <p>时机为 {@code afterSingletonsInstantiated}，早于 auto-start 连接网关；
 * Bean 间按类级 {@code @Order} 排序，同一 Bean 内方法按方法级 {@code @Order} 排序。
 * 签名非法（参数个数/类型不符、两个注解同标一个方法）在启动阶段抛
 * {@link IllegalStateException} 快速失败。</p>
 */
public class QQBotAnnotatedListenerRegistrar implements SmartInitializingSingleton, ApplicationContextAware {

    private static final Logger log = LoggerFactory.getLogger(QQBotAnnotatedListenerRegistrar.class);

    private final ObjectProvider<QQBotClient> clientProvider;
    private ApplicationContext applicationContext;

    public QQBotAnnotatedListenerRegistrar(ObjectProvider<QQBotClient> clientProvider) {
        this.clientProvider = clientProvider;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        QQBotClient client = clientProvider.getIfAvailable();
        if (client == null) {
            return;
        }
        ConfigurableListableBeanFactory beanFactory =
                (ConfigurableListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();
        List<String> beanNames = new ArrayList<>(List.of(beanFactory.getBeanDefinitionNames()));
        beanNames.sort(Comparator.comparingInt(name -> classOrder(beanFactory.getType(name))));

        List<LifecycleRegistration> lifecycleRegistrations = new ArrayList<>();
        int eventMethods = 0;
        int lifecycleMethods = 0;
        for (String name : beanNames) {
            Class<?> type = beanFactory.getType(name);
            if (type == null || type == QQBotAnnotatedListenerRegistrar.class) {
                continue;
            }
            Class<?> userType = ClassUtils.getUserClass(type);
            Map<Method, ScanResult> annotated =
                    MethodIntrospector.selectMethods(userType, (MethodIntrospector.MetadataLookup<ScanResult>) this::inspect);
            List<Method> methods = new ArrayList<>(annotated.keySet());
            methods.sort(AnnotationAwareOrderComparator.INSTANCE);
            for (Method method : methods) {
                ScanResult result = annotated.get(method);
                if (result.kind() == Kind.EVENT) {
                    registerEvent(client, name, method, result.targets());
                    eventMethods++;
                } else {
                    for (Class<?> target : result.targets()) {
                        lifecycleRegistrations.add(new LifecycleRegistration(target, name, method));
                    }
                    lifecycleMethods++;
                }
            }
        }
        if (!lifecycleRegistrations.isEmpty()) {
            client.onGatewayLifecycle(new AnnotationLifecycleAdapter(lifecycleRegistrations));
        }
        if (eventMethods > 0 || lifecycleMethods > 0) {
            log.info("QQBot 注解监听器注册完成：@QQBotEvent 方法 {} 个，@QQBotLifecycle 方法 {} 个",
                    eventMethods, lifecycleMethods);
        }
    }

    private ScanResult inspect(Method method) {
        QQBotEvent eventAnn = AnnotatedElementUtils.findMergedAnnotation(method, QQBotEvent.class);
        QQBotLifecycle lifecycleAnn = AnnotatedElementUtils.findMergedAnnotation(method, QQBotLifecycle.class);
        if (eventAnn != null && lifecycleAnn != null) {
            throw new IllegalStateException("@QQBotEvent 与 @QQBotLifecycle 不能同时标注同一方法: " + method);
        }
        if (eventAnn == null && lifecycleAnn == null) {
            return null;
        }
        boolean isEvent = eventAnn != null;
        Class<?> base = isEvent ? BotEvent.class : GatewayLifecycleEvent.class;
        Class<?>[] declared = isEvent ? eventAnn.value() : lifecycleAnn.value();
        Class<?>[] targets = resolveTargets(method, declared, base,
                isEvent ? "@QQBotEvent" : "@QQBotLifecycle");
        return new ScanResult(isEvent ? Kind.EVENT : Kind.LIFECYCLE, targets);
    }

    private Class<?>[] resolveTargets(Method method, Class<?>[] declared, Class<?> base, String annotationName) {
        if (method.getParameterCount() != 1) {
            throw new IllegalStateException(annotationName + " 方法必须且只能有一个事件参数: " + method);
        }
        Class<?> paramType = method.getParameterTypes()[0];
        if (!base.isAssignableFrom(paramType)) {
            throw new IllegalStateException(annotationName + " 方法参数须为 " + base.getSimpleName()
                    + " 或其子类型，当前为 " + paramType.getName() + ": " + method);
        }
        Set<Class<?>> targets = new LinkedHashSet<>();
        if (declared.length == 0) {
            targets.add(paramType);
        } else {
            for (Class<?> t : declared) {
                if (!paramType.isAssignableFrom(t)) {
                    throw new IllegalStateException(annotationName + " 指定的事件类型 " + t.getName()
                            + " 无法赋给方法参数类型 " + paramType.getName() + ": " + method);
                }
                targets.add(t);
            }
        }
        return targets.toArray(Class<?>[]::new);
    }

    private void registerEvent(QQBotClient client, String beanName, Method method, Class<?>[] targets) {
        for (Class<?> target : targets) {
            @SuppressWarnings("unchecked")
            Class<? extends BotEvent> eventType = (Class<? extends BotEvent>) target;
            client.on(eventType, event -> invoke(beanName, method, event));
        }
    }

    private int classOrder(Class<?> type) {
        if (type == null) {
            return Ordered.LOWEST_PRECEDENCE;
        }
        Order order = AnnotatedElementUtils.findMergedAnnotation(ClassUtils.getUserClass(type), Order.class);
        return order != null ? order.value() : Ordered.LOWEST_PRECEDENCE;
    }

    private void invoke(String beanName, Method method, Object arg) {
        Object bean = applicationContext.getBean(beanName);
        ReflectionUtils.makeAccessible(method);
        ReflectionUtils.invokeMethod(method, bean, arg);
    }

    private record ScanResult(Kind kind, Class<?>[] targets) {
    }

    enum Kind {
        EVENT, LIFECYCLE
    }

    private record LifecycleRegistration(Class<?> type, String beanName, Method method) {
    }

    /** 单个适配器汇聚所有 @QQBotLifecycle 方法，按登记的参数类型分派对应回调。 */
    private class AnnotationLifecycleAdapter implements GatewayLifecycleListener {

        private final List<LifecycleRegistration> registrations;

        AnnotationLifecycleAdapter(List<LifecycleRegistration> registrations) {
            this.registrations = List.copyOf(registrations);
        }

        @Override
        public void onConnected(String sessionId, boolean resumed) {
            fire(new Connected(sessionId, resumed));
        }

        @Override
        public void onReconnecting(int attempt, long delayMs, String mode) {
            fire(new Reconnecting(attempt, delayMs, mode));
        }

        @Override
        public void onFatal(int code, String message) {
            fire(new Fatal(code, message));
        }

        @Override
        public void onShutdown() {
            fire(new Shutdown());
        }

        private void fire(GatewayLifecycleEvent event) {
            for (LifecycleRegistration reg : registrations) {
                if (reg.type().isInstance(event)) {
                    try {
                        invoke(reg.beanName(), reg.method(), event);
                    } catch (Exception e) {
                        log.error("生命周期监听方法执行异常 event={} method={}",
                                event.getClass().getSimpleName(), reg.method(), e);
                    }
                }
            }
        }
    }
}
