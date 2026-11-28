package ai.caramel.support.web;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ai.caramel.support.HttpTestClient;
import ai.caramel.support.TestcontainersConfiguration;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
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
@Import(TestcontainersConfiguration.class)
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
        // Signed up before the clock starts, so that call is not part of the timings.
        HttpTestClient client = new HttpTestClient(port);
        assertThat(client.register("flush-" + UUID.randomUUID() + "@example.com", "mwqzkvtrbhxy-flush")
                        .statusCode())
                .isEqualTo(201);
        String body = "{\"conversationId\":\"" + UUID.randomUUID() + "\",\"message\":\"hi\"}";

        Map<String, Long> seen = new HashMap<>();
        long start = System.nanoTime();
        HttpResponse<InputStream> reply = client.postStream("/api/chat", body);
        assertThat(reply.statusCode()).isEqualTo(200);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(reply.body(), UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("event:")) {
                    String name = line.substring("event:".length()).trim();
                    long elapsed = (System.nanoTime() - start) / 1_000_000L;
                    seen.putIfAbsent(name, elapsed);
                }
            }
        }
        assertThat(seen).containsKeys("token", "done");
        return seen;
    }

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
