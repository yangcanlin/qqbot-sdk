package cn.meilinkj.qqbot.runtime;

/**
 * 机器人实例增删回调（2.0+）：配置源热更新后，宿主据此把插件、注解订阅等
 * 装配到新实例上（Spring Boot Starter 即用此机制给新增机器人补装 Bean）。
 *
 * <p>回调在管理器变更锁内执行，实现应尽快返回；抛出的异常会被记录但不影响实例增删结果。</p>
 */
public interface QQBotManagerListener {

    /** 实例已创建并登记（是否已连接取决于定义的 {@code autoStart}）。 */
    default void onBotAdded(QQBot bot) {
    }

    /** 实例已卸载插件并释放资源。 */
    default void onBotRemoved(QQBot bot) {
    }
}
