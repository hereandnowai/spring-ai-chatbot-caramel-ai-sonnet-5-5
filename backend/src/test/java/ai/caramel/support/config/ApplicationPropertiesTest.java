package ai.caramel.support.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Properties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

/** Pins the shipped values that thinking depends on (feature 003, research R-5 to R-7). */
class ApplicationPropertiesTest {

    private static Properties properties;

    @BeforeAll
    static void load() throws IOException {
        properties = PropertiesLoaderUtils.loadProperties(
                new ClassPathResource("application.properties"));
    }

    @Test
    void modelReturnsThoughtsWithinTheLargerTokenLimit() {
        assertThat(properties.getProperty("spring.ai.google.genai.chat.include-thoughts"))
                .isEqualTo("true");
        assertThat(properties.getProperty("spring.ai.google.genai.chat.max-output-tokens"))
                .isEqualTo("2048");
    }

    @Test
    void replyDeadlineFiresBeforeTheProviderTimeout() {
        assertThat(properties.getProperty("support.provider.timeout")).isEqualTo("65s");
        assertThat(properties.getProperty("support.reply.first-token-timeout")).isEqualTo("30s");
        assertThat(properties.getProperty("support.reply.deadline")).isEqualTo("60s");
    }

    @Test
    void thinkingIsEnabledAndHasAKnownMode() {
        assertThat(properties.getProperty("support.reply.thinking.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("support.reply.thinking.mode")).isIn("native", "tags");
    }

    /**
     * Feature 002, research A-9: the connection comes from the environment or {@code .env}, the
     * schema comes from Flyway only, and Compose starts the development database without stopping
     * it.
     */
    @Test
    void databaseComesFromTheEnvironmentAndOnlyFlywayChangesTheSchema() {
        assertThat(properties.getProperty("spring.datasource.url"))
                .isEqualTo("${DB_URL:jdbc:postgresql://localhost:5432/caramel}");
        assertThat(properties.getProperty("spring.datasource.username"))
                .isEqualTo("${DB_USERNAME:caramel}");
        assertThat(properties.getProperty("spring.datasource.password"))
                .isEqualTo("${DB_PASSWORD:}");
        assertThat(properties.getProperty("spring.datasource.hikari.connection-timeout"))
                .isEqualTo("5000");
        assertThat(properties.getProperty("spring.sql.init.mode")).isEqualTo("never");
        assertThat(properties.getProperty("spring.docker.compose.lifecycle-management"))
                .isEqualTo("start-only");
        assertThat(properties.getProperty("spring.docker.compose.file"))
                .isEqualTo("../compose.yaml");
    }
}
