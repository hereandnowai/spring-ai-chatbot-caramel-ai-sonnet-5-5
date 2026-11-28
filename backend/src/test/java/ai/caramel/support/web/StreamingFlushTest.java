package ai.caramel.support.web;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ai.caramel.support.TestSessionConfiguration;
import ai.caramel.support.TestcontainersConfiguration;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpCookie;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Flux;

/**
 * Checks over a real HTTP port that tokens are flushed as the model produces them (spec SC-001,
 * research R-9). The model is stubbed to emit one chunk every 400 ms. If the stack buffered the
 * reply, every event would arrive together at the end, and the gap between the first token and
 * the done event would be near zero.
 *
 * <p>Uses a placeholder key and a mocked model, so it needs no network and no real key.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.ai.google.genai.api-key=test-key-not-real",
            "support.reply.thinking.mode=native"
        })
@Import({TestcontainersConfiguration.class, TestSessionConfiguration.class})
class StreamingFlushTest {

    @LocalServerPort
    private int port;

    @MockitoBean
    private ChatModel chatModel;

    @BeforeEach
    void stubSlowModel() {
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.interval(Duration.ofMillis(400)).take(3).map(i -> chunk("tok" + i)));
    }

    @Test
    void tokensArriveWhileTheReplyIsStillBeingGenerated() throws Exception {
        Map<String, Long> firstSeenAtMillis = readEventTimes();

        long firstToken = firstSeenAtMillis.get("token");
        long done = firstSeenAtMillis.get("done");

        assertThat(done - firstToken)
                .as("gap between first token and done, in ms (buffered output would be ~0)")
                .isGreaterThan(500);
    }

    /**
     * The Google SDK stream is blocking: it produces each part on the thread that subscribed. If
     * that were the request thread, nothing would reach the client until the whole reply was done
     * (feature 003, research R-4).
     */
    @Test
    void thinkingArrivesWhileABlockingModelIsStillGenerating() throws Exception {
        when(chatModel.stream(any(Prompt.class))).thenReturn(blockingReply());

        Map<String, Long> firstSeenAtMillis = readEventTimes();

        assertThat(firstSeenAtMillis).containsKey("thinking");
        assertThat(firstSeenAtMillis.get("done") - firstSeenAtMillis.get("thinking"))
                .as("gap between first thinking and done, in ms (buffered output would be ~0)")
                .isGreaterThan(500);
    }

    /** Returns, for each SSE event name, the time in ms at which its first line arrived. */
    private Map<String, Long> readEventTimes() throws Exception {
        // Signed in before the clock starts, so these two calls are not part of the timings.
        SignedInCookies cookies = signIn();
        HttpURLConnection connection = (HttpURLConnection)
                URI.create("http://localhost:" + port + "/api/chat").toURL().openConnection();
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Accept", "text/event-stream");
        connection.setRequestProperty(
                "Cookie", "JSESSIONID=" + cookies.sessionId() + "; XSRF-TOKEN=" + cookies.csrfToken());
        connection.setRequestProperty("X-XSRF-TOKEN", cookies.csrfToken());
        String body = "{\"conversationId\":\"" + UUID.randomUUID() + "\",\"message\":\"hi\"}";
        try (OutputStream out = connection.getOutputStream()) {
            out.write(body.getBytes(UTF_8));
        }

        Map<String, Long> seen = new HashMap<>();
        long start = System.nanoTime();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(connection.getInputStream(), UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("event:")) {
                    String name = line.substring("event:".length()).trim();
                    long elapsed = (System.nanoTime() - start) / 1_000_000L;
                    seen.putIfAbsent(name, elapsed);
                }
            }
        } finally {
            connection.disconnect();
        }
        assertThat(seen).containsKeys("token", "done");
        return seen;
    }

    /** A CSRF token from the first call the app makes, and a signed-in session. */
    private SignedInCookies signIn() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<Void> me = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/me")).build(),
                    HttpResponse.BodyHandlers.discarding());
            HttpResponse<Void> session = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/test-support/session"))
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.discarding());
            return new SignedInCookies(cookie(session, "JSESSIONID"), cookie(me, "XSRF-TOKEN"));
        }
    }

    private static String cookie(HttpResponse<?> response, String name) {
        return response.headers().allValues("Set-Cookie").stream()
                .flatMap(header -> HttpCookie.parse(header).stream())
                .filter(cookie -> cookie.getName().equals(name))
                .map(HttpCookie::getValue)
                .findFirst()
                // The message names the cookie only: header values are credentials.
                .orElseThrow(() -> new AssertionError("No " + name + " cookie was set"));
    }

    private record SignedInCookies(String sessionId, String csrfToken) {}

    /** One thought, then three answer chunks, each after 400 ms spent on the subscribing thread. */
    private static Flux<ChatResponse> blockingReply() {
        return Flux.generate(() -> 0, (step, sink) -> {
            pause(Duration.ofMillis(400));
            if (step == 0) {
                sink.next(thought("plan"));
            } else if (step <= 3) {
                sink.next(chunk("tok" + step));
            } else {
                sink.complete();
            }
            return step + 1;
        });
    }

    private static ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static ChatResponse thought(String text) {
        return new ChatResponse(List.of(new Generation(AssistantMessage.builder()
                .content(text)
                .properties(Map.of("isThought", true))
                .build())));
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
