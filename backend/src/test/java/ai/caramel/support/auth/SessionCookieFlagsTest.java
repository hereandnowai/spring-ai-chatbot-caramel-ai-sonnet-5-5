package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;

import ai.caramel.support.HttpTestClient;
import ai.caramel.support.TestcontainersConfiguration;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Constitution VI: the session travels in an {@code HttpOnly}, {@code SameSite=Lax}, {@code Secure}
 * cookie, and its identifier appears nowhere else. Checked over a real port, because the servlet
 * container writes this cookie.
 *
 * <p>The session id is a credential, so no assertion here prints it.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.ai.google.genai.api-key=test-key-not-real",
            // A developer's .env may turn the flag off for local HTTP; this test is about on.
            "SESSION_COOKIE_SECURE=true"
        })
@Import(TestcontainersConfiguration.class)
class SessionCookieFlagsTest {

    private static final String PASSWORD = "mwqzkvtrbhxy-cookie-flags";

    @LocalServerPort
    private int port;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void theSessionCookieSetAtSignUpIsHttpOnlyLaxAndSecure() throws Exception {
        HttpTestClient client = new HttpTestClient(port);

        HttpResponse<String> signUp = client.register(randomEmail(), PASSWORD);

        assertThat(signUp.statusCode()).isEqualTo(201);
        assertProtectedSessionCookie(signUp);
    }

    @Test
    void theSessionIdAppearsInNoBodyAndNoUrl() throws Exception {
        HttpTestClient client = new HttpTestClient(port);

        HttpResponse<String> signUp = client.register(randomEmail(), PASSWORD);
        String sessionId = sessionId(client);

        assertSessionIdStaysInTheCookie(signUp, sessionId);
        // Later calls, signed in with that cookie.
        assertSessionIdStaysInTheCookie(client.get("/api/auth/me"), sessionId);
        assertSessionIdStaysInTheCookie(client.delete("/api/chat/" + UUID.randomUUID()), sessionId);
    }

    @Test
    void theSessionCookieIsSecureUnlessConfigurationSaysOtherwise() throws IOException {
        Properties shipped = PropertiesLoaderUtils.loadProperties(
                new ClassPathResource("application.properties"));

        assertThat(shipped.getProperty("server.servlet.session.cookie.secure"))
                .isEqualTo("${SESSION_COOKIE_SECURE:true}");
    }

    private static void assertProtectedSessionCookie(HttpResponse<String> response) {
        List<String> sessionCookies = response.headers().allValues("Set-Cookie").stream()
                .filter(header -> header.startsWith("JSESSIONID="))
                .toList();
        assertThat(sessionCookies.size()).as("JSESSIONID cookies set").isEqualTo(1);
        // The attributes only: the first part holds the session id.
        List<String> attributes = Arrays.stream(sessionCookies.getFirst().split(";"))
                .skip(1)
                .map(attribute -> attribute.trim().toLowerCase(Locale.ROOT))
                .toList();
        assertThat(attributes).contains("httponly", "samesite=lax", "secure");
    }

    private static String sessionId(HttpTestClient client) {
        String sessionId = client.cookies().get("JSESSIONID");
        assertThat(sessionId != null && !sessionId.isBlank()).as("a session cookie is held").isTrue();
        return sessionId;
    }

    private static void assertSessionIdStaysInTheCookie(HttpResponse<String> response, String sessionId) {
        assertThat(response.body().contains(sessionId)).as("session id in a response body").isFalse();
        List<String> locations = response.headers().allValues("Location");
        assertThat(locations.stream().anyMatch(location -> location.contains(sessionId)))
                .as("session id in a Location header")
                .isFalse();
        // Neither the URL asked for nor one the server points to carries a session id.
        assertThat(response.uri().toString().toLowerCase(Locale.ROOT).contains("jsessionid"))
                .as("jsessionid in the request URL")
                .isFalse();
        assertThat(locations.stream()
                        .anyMatch(location -> location.toLowerCase(Locale.ROOT).contains("jsessionid")))
                .as("jsessionid in a Location header")
                .isFalse();
        assertThat(response.body().toLowerCase(Locale.ROOT).contains("jsessionid"))
                .as("jsessionid in a response body")
                .isFalse();
    }

    private static String randomEmail() {
        return "cookie-" + UUID.randomUUID() + "@example.com";
    }
}
