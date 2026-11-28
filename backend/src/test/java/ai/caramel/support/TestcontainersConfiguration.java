package ai.caramel.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The PostgreSQL database for every test that starts the full application (feature 002, research
 * A-19). Import it with {@code @Import(TestcontainersConfiguration.class)}; the service connection
 * then replaces the {@code spring.datasource.*} settings. Needs a running Docker engine.
 *
 * <p>One container serves the whole test run, so tests share its data and must use their own random
 * values.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")) {

        /**
         * Spring stops a container bean when its context closes. This one is shared by every cached
         * context, so it stays up; Testcontainers removes it after the JVM exits.
         */
        @Override
        public void stop() {
        }
    }
            // Each cached test context keeps its own connection pool against this one database.
            .withCommand("postgres", "-c", "max_connections=300");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return POSTGRES;
    }
}
