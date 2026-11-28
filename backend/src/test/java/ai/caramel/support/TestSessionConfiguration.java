package ai.caramel.support;

import ai.caramel.support.auth.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Temporary: gives a test over a real port a real signed-in session, until the sign-up endpoint
 * exists. {@code POST /test-support/session} signs the caller in as a random user. Tests only.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestSessionConfiguration {

    /** Comes before the application's chain, and covers only the test path. */
    @Bean
    @Order(0)
    SecurityFilterChain testSupportFilterChain(HttpSecurity http) {
        return http.securityMatcher("/test-support/**")
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .build();
    }

    /**
     * Spring registers this nested class as a bean because it is a component inside an imported
     * configuration. A {@code @Bean} method as well would map the path twice and stop startup.
     */
    @RestController
    static class TestSessionController {

        private final SecurityContextRepository securityContextRepository;

        TestSessionController(SecurityContextRepository securityContextRepository) {
            this.securityContextRepository = securityContextRepository;
        }

        @PostMapping("/test-support/session")
        void signIn(HttpServletRequest request, HttpServletResponse response) {
            AuthenticatedUser user = AuthTestSupport.randomUser();
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
            securityContextRepository.saveContext(context, request, response);
        }
    }
}
