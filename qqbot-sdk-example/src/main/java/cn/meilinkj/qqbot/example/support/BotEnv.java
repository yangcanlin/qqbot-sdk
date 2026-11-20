package cn.meilinkj.qqbot.example.support;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.gateway.Intents;

import java.util.Locale;

/**
 * 示例公共支撑：凭证只从环境变量读，目标 ID 只从命令行参数读，代码里不留任何真实值。
 *
 * <p>环境变量命名约定：{@code QQBOT_<实例名大写>_APP_ID} 与 {@code QQBOT_<实例名大写>_APP_SECRET}，
 * 例如 {@code main} 对应 {@code QQBOT_MAIN_APP_ID}。</p>
 */
public final class BotEnv {

    private BotEnv() {
    }

    /** 读取必填环境变量，缺失时给出可直接照抄的 export 提示。 */
    public static String require(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("缺少环境变量 " + name + "，请先 export " + name + "=<值>");
        }
        return value;
    }

    /** 读取可选环境变量：缺失返回 null，用来表达"这台不配就跳过"。 */
    public static String optional(String name) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * 按实例名从环境变量装配配置。
     *
     * @param instance 实例名，决定读哪两个环境变量
     * @param intents  要订阅的事件位；不传则用 SDK 默认的群聊+单聊
     */
    public static QQBotConfig config(String instance, Intents... intents) {
        String prefix = "QQBOT_" + instance.toUpperCase(Locale.ROOT) + "_";
        QQBotConfig.Builder builder = QQBotConfig.builder(require(prefix + "APP_ID"), require(prefix + "APP_SECRET"));
        if (intents.length > 0) {
            builder.intents(Intents.of(intents));
        }
        return builder.build();
    }

    /** 读取命令行参数，缺失时抛带用法的异常，避免拿 null 去调接口。 */
    public static String arg(String[] args, int index, String usage) {
        if (args.length <= index || args[index].isBlank()) {
            throw new IllegalArgumentException("用法: " + usage);
        }
        return args[index];
    }
}
