package cn.meilinkj.qqbot.spring;

import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.gateway.Intents;
import cn.meilinkj.qqbot.runtime.QQBot;
import cn.meilinkj.qqbot.runtime.QQBotConfigSource;
import cn.meilinkj.qqbot.runtime.QQBotDefinition;
import cn.meilinkj.qqbot.runtime.QQBotManager;
import cn.meilinkj.qqbot.runtime.QQBotStatus;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starter 自动装配测试（2.0）：分层属性绑定与继承、启动期校验、配置源条件装配、就绪后挂载。
 */
class QQBotAutoConfigurationTest {

    private static final long GROUP_AND_C2C = Intents.GROUP_AND_C2C_EVENT.getValue();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QQBotAutoConfiguration.class));

    /** 两台实例：main 走默认，backup 显式备机。 */
    private ApplicationContextRunner withTwoBots() {
        return runner.withPropertyValues(
                "qqbot.shared.intents=" + GROUP_AND_C2C,
                "qqbot.shared.requests-per-second=50",
                "qqbot.bots.main.app-id=10001",
                "qqbot.bots.main.app-secret=secret-main",
                "qqbot.bots.main.auto-start=false",
                "qqbot.bots.backup.app-id=10002",
                "qqbot.bots.backup.app-secret=secret-backup",
                "qqbot.bots.backup.auto-start=false",
                "qqbot.bots.backup.passive=true",
                "qqbot.bots.backup.requests-per-second=5");
    }

    @Test
    void bindsOneDefinitionPerBotWithSharedInheritance() {
        withTwoBots().run(context -> {
            assertThat(context).hasSingleBean(QQBotManager.class);
            List<QQBotDefinition> definitions = context.getBean(QQBotConfigSource.class).load();

            assertThat(definitions).extracting(QQBotDefinition::name).containsExactly("main", "backup");

            QQBotDefinition main = definitions.get(0);
            assertThat(main.config().getAppId()).isEqualTo("10001");
            assertThat(main.config().getIntents()).isEqualTo(GROUP_AND_C2C);
            assertThat(main.config().getRequestsPerSecond()).isEqualTo(50);
            assertThat(main.autoStart()).isFalse();
            assertThat(main.passive()).isFalse();

            QQBotDefinition backup = definitions.get(1);
            assertThat(backup.passive()).isTrue();
            assertThat(backup.config().getRequestsPerSecond()).isEqualTo(5);
            assertThat(backup.config().getIntents()).isEqualTo(GROUP_AND_C2C);
        });
    }

    @Test
    void unconfiguredFieldsFallBackToSdkDefaults() {
        runner.withPropertyValues("qqbot.bots.main.app-id=10001", "qqbot.bots.main.app-secret=secret")
                .run(context -> {
                    QQBotConfigSource source = context.getBean(QQBotConfigSource.class);
                    QQBotDefinition def = source.load().get(0);
                    assertThat(def.config().getIntents()).isEqualTo(GROUP_AND_C2C);
                    assertThat(def.config().getReconnectSameErrorLimit()).isEqualTo(5);
                    assertThat(def.autoStart()).isTrue();
                    assertThat(def.passive()).isFalse();
                });
    }

    @Test
    void bootsWithoutAnyBotAndLeavesManagerUnattached() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            QQBotManager manager = context.getBean(QQBotManager.class);

            runStartupRunner(context.getBean(ApplicationRunner.class));

            // 空清单不挂 properties 配置源：运行期手工添加的机器人才不会被后续同步覆盖
            assertThat(manager.source()).isNull();
            assertThat(manager.names()).isEmpty();
        });
    }

    @Test
    void addsBotsAtRuntimeAfterEmptyStartup() {
        runner.run(context -> {
            runStartupRunner(context.getBean(ApplicationRunner.class));
            QQBotManager manager = context.getBean(QQBotManager.class);

            manager.add(QQBotDefinition.builder("ui-added",
                    QQBotConfig.builder("10001", "secret-ui").build()).autoStart(false).build());

            assertThat(manager.names()).containsExactly("ui-added");
            assertThat(manager.first().status()).isEqualTo(QQBotStatus.STOPPED);
        });
    }

    @Test
    void startupFailsWhenCredentialsMissing() {
        runner.withPropertyValues("qqbot.bots.main.app-id=10001", "qqbot.bots.main.app-secret=secret",
                        "qqbot.bots.backup.app-id=10002")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasMessageContaining("缺少 app-id/app-secret")
                            .hasMessageContaining("backup");
                });
    }

    @Test
    void backsOffWhenUserProvidesItsOwnConfigSource() {
        runner.withPropertyValues("qqbot.attach-at-startup=false")
                .withUserConfiguration(CustomSourceConfig.class)
                .run(context -> {
                    assertThat(context).doesNotHaveBean(PropertiesQQBotConfigSource.class);
                    assertThat(context.getBean(QQBotConfigSource.class)).isInstanceOf(DatabaseStyleSource.class);
                });
    }

    @Test
    void attachesConfigSourceAfterStartup() {
        withTwoBots().run(context -> {
            QQBotManager manager = context.getBean(QQBotManager.class);
            assertThat(manager.names()).isEmpty();

            runStartupRunner(context.getBean(ApplicationRunner.class));

            assertThat(manager.names()).containsExactly("main", "backup");
            QQBot main = manager.get("main");
            QQBot backup = manager.get("backup");
            assertThat(main.isPassive()).isFalse();
            assertThat(backup.isPassive()).isTrue();
            // auto-start=false：实例已建好但不连网关，凭证校验与订阅装配可离线完成
            assertThat(main.status()).isEqualTo(QQBotStatus.STOPPED);
            assertThat(backup.status()).isEqualTo(QQBotStatus.STOPPED);
        });
    }

    @Test
    void attachDisabledKeepsManagerEmpty() {
        runner.withPropertyValues("qqbot.attach-at-startup=false",
                        "qqbot.bots.main.app-id=10001", "qqbot.bots.main.app-secret=secret")
                .run(context -> {
                    runStartupRunner(context.getBean(ApplicationRunner.class));
                    assertThat(context.getBean(QQBotManager.class).names()).isEmpty();
                });
    }

    @Test
    void managerReleasesBotsOnContextClose() {
        withTwoBots().run(context -> {
            QQBotManager manager = context.getBean(QQBotManager.class);
            runStartupRunner(context.getBean(ApplicationRunner.class));
            assertThat(manager.bots()).hasSize(2);

            ((ConfigurableApplicationContext) context).close();

            assertThat(manager.names()).isEmpty();
        });
    }

    /** ApplicationContextRunner 不会自动跑 ApplicationRunner，挂载这一步手动触发一次。 */
    private static void runStartupRunner(ApplicationRunner attachRunner) throws Exception {
        attachRunner.run(new DefaultApplicationArguments(new String[0]));
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomSourceConfig {

        @Bean
        QQBotConfigSource customConfigSource() {
            return new DatabaseStyleSource();
        }
    }

    /** 业务方自带配置源的典型形态：实例清单来自数据库或配置中心。 */
    static class DatabaseStyleSource implements QQBotConfigSource {

        @Override
        public List<QQBotDefinition> load() {
            return List.of(QQBotDefinition.builder("custom", QQBotConfig.builder("custom", "custom-secret").build())
                    .autoStart(false)
                    .build());
        }
    }
}
