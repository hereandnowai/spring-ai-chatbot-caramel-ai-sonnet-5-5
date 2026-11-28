package ai.caramel.support.web;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * The catch-all handler must not turn a security refusal into a 500 (feature 002, research A-13).
 * The handler passes it on unchanged, so the security filter chain can answer 401 or 403.
 */
class SecurityExceptionPassThroughTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void anAccessDeniedExceptionIsThrownOn() {
        AccessDeniedException refusal = new AccessDeniedException("denied");

        assertThatThrownBy(() -> handler.securityFailure(refusal)).isSameAs(refusal);
    }

    @Test
    void anAuthenticationExceptionIsThrownOn() {
        BadCredentialsException refusal = new BadCredentialsException("bad credentials");

        assertThatThrownBy(() -> handler.securityFailure(refusal)).isSameAs(refusal);
    }
}
