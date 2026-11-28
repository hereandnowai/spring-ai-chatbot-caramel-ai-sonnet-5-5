package ai.caramel.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import ai.caramel.support.auth.AuthenticatedUser;
import java.util.UUID;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Signs MockMvc requests in (feature 002, research A-19). No account row is needed. */
public final class AuthTestSupport {

    private AuthTestSupport() {}

    /** A user with a random id and email, and no password hash. */
    public static AuthenticatedUser randomUser() {
        UUID id = UUID.randomUUID();
        return new AuthenticatedUser(id, "user-" + id + "@example.com", null);
    }

    /** Sends the request as this user, with a valid CSRF token. */
    public static RequestPostProcessor signedIn(AuthenticatedUser account) {
        return request -> csrf().postProcessRequest(user(account).postProcessRequest(request));
    }
}
