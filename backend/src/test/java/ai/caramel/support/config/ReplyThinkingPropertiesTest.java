package ai.caramel.support.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** Binding and defaults of the thinking settings (feature 003, data-model.md "Configuration"). */
class ReplyThinkingPropertiesTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(PropertiesConfig.class);

    @Test
    void defaultsEnableNativeThinking() {
        contextRunner.run(context -> {
            SupportProperties properties = context.getBean(SupportProperties.class);

            assertThat(properties.reply().thinking().enabled()).isTrue();
            assertThat(properties.reply().thinking().mode())
                    .isEqualTo(SupportProperties.Reply.Thinking.Mode.NATIVE);
            assertThat(properties.provider().timeout()).isEqualTo(Duration.ofSeconds(65));
            assertThat(properties.reply().firstTokenTimeout()).isEqualTo(Duration.ofSeconds(30));
            assertThat(properties.reply().deadline()).isEqualTo(Duration.ofSeconds(60));
        });
    }

    @Test
    void bindsDisabledThinkingAndTagsMode() {
        contextRunner
                .withPropertyValues(
                        "support.reply.thinking.enabled=false",
                        "support.reply.thinking.mode=tags")
                .run(context -> {
                    SupportProperties properties = context.getBean(SupportProperties.class);

                    assertThat(properties.reply().thinking().enabled()).isFalse();
                    assertThat(properties.reply().thinking().mode())
                            .isEqualTo(SupportProperties.Reply.Thinking.Mode.TAGS);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SupportProperties.class)
    static class PropertiesConfig {}
}
