package ai.caramel.support.live;

import static org.assertj.core.api.Assertions.assertThat;

import ai.caramel.support.TestcontainersConfiguration;
import com.google.genai.errors.ApiException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.google.genai.metadata.GoogleGenAiUsage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.Resource;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/**
 * Research spike R-1 of feature 003: does the configured model return thought parts through the
 * Google GenAI starter? The answer chooses between native thoughts and the tagged-text fallback.
 * It also measures what the design depends on: token use at different output limits, behaviour when
 * thoughts are not requested, thinking-budget support, and which thread a stream blocks.
 *
 * <p>Only counts, sizes, timings, and status codes are recorded, in
 * {@code target/eval-report/thinking-spike.txt}. Thinking and answer text are never written.
 *
 * <p>Skipped unless {@code GOOGLE_API_KEY} is set. Never runs in CI.
 */
@SpringBootTest(properties = "spring.ai.google.genai.chat.include-thoughts=true")
@EnabledIfEnvironmentVariable(named = "GOOGLE_API_KEY", matches = ".+")
@Import(TestcontainersConfiguration.class)
class ThinkingSmokeIT {

    private static final Path REPORT = Path.of("target", "eval-report", "thinking-spike.txt");

    private static final String QUESTION =
            "Our requests to the inference API sometimes fail with HTTP 429. What does that mean, "
                    + "and how should we handle it?";

    private static final String LONG_QUESTION =
            "Walk me through production-grade handling of rate limit errors from an LLM inference "
                    + "API: retries, exponential backoff with jitter, request queueing, and "
                    + "streaming timeouts. Include complete example code in Python and TypeScript.";

    /** The provider answers 503 during demand spikes, so a run is repeated a few times. */
    private static final int ATTEMPTS = 4;

    @Autowired
    ChatModel chatModel;

    @Value("classpath:prompts/support-system.st")
    Resource systemPrompt;

    @BeforeAll
    static void startReport() throws IOException {
        Files.createDirectories(REPORT.getParent());
        Files.deleteIfExists(REPORT);
    }

    /** The gate: native thoughts are usable only if thought parts and answer parts both arrive. */
    @Test
    void streamsThoughtPartsSeparatelyFromAnswerParts() throws IOException {
        Run run = run("include-thoughts=true (property)", QUESTION, options -> options);

        assertThat(run.error).as("provider error").isNull();
        assertThat(run.thoughtParts).as("thought parts").isPositive();
        assertThat(run.answerParts).as("answer parts").isPositive();
    }

    @Test
    void reportsWhatArrivesWhenThoughtsAreNotRequested() throws IOException {
        run("include-thoughts=false (per request)", QUESTION, options -> options.includeThoughts(false));
        run("include-thoughts unset (feature 001 behaviour)", QUESTION,
                options -> options.includeThoughts(null));
    }

    @Test
    void reportsTokenUseAtDifferentOutputLimits() throws IOException {
        for (int limit : new int[] {400, 1024, 2048}) {
            run("long question, thoughts on, max-output-tokens=" + limit, LONG_QUESTION,
                    options -> options.maxOutputTokens(limit));
        }
        run("long question, thoughts off, max-output-tokens=2048", LONG_QUESTION,
                options -> options.includeThoughts(false).maxOutputTokens(2048));
    }

    /** Sizes the output limit: typical support questions, then the long one with more room. */
    @Test
    void reportsWhetherTypicalAnswersFitTheOutputLimit() throws IOException {
        for (String question : List.of(
                "How do I stream a chat completion from the API? Show a short Python example.",
                "How should I choose between a small model and a large model for my workload?",
                "Our p95 latency doubled this week. What should we check, step by step?")) {
            run("typical: " + question, question, options -> options.maxOutputTokens(2048));
        }
        run("long question, max-output-tokens=4096", LONG_QUESTION,
                options -> options.maxOutputTokens(4096));
    }

    @Test
    void reportsWhetherThinkingBudgetIsAccepted() throws IOException {
        run("thinking-budget=1024", QUESTION, options -> options.thinkingBudget(1024));
        run("thinking-budget=0", QUESTION, options -> options.thinkingBudget(0));
    }

    /**
     * Without the memory advisor nothing moves the blocking SDK stream off the subscribing thread.
     * This records how long {@code subscribe()} takes to return, with and without
     * {@code subscribeOn}.
     */
    @Test
    void reportsHowLongSubscribeBlocksTheCallingThread() throws Exception {
        ChatClient client = ChatClient.builder(chatModel).build();
        for (boolean offload : new boolean[] {false, true}) {
            for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
                if (measureSubscribe(client, offload)) {
                    break;
                }
                pause(Duration.ofSeconds(20));
            }
        }
    }

    /** One timed subscription. Returns false if the provider failed, so it can be repeated. */
    private boolean measureSubscribe(ChatClient client, boolean offload) throws Exception {
        Flux<ChatResponse> reply = client.prompt().user(QUESTION).stream().chatResponse();
        if (offload) {
            reply = reply.subscribeOn(Schedulers.boundedElastic());
        }
        long start = System.nanoTime();
        AtomicLong firstAt = new AtomicLong();
        AtomicReference<String> failure = new AtomicReference<>();
        CountDownLatch ended = new CountDownLatch(1);
        Disposable subscription = reply.subscribe(
                response -> firstAt.compareAndSet(0, System.nanoTime()),
                error -> {
                    failure.set(describe(error));
                    ended.countDown();
                },
                ended::countDown);
        long returnedAfter = millisSince(start);
        boolean finished = ended.await(90, TimeUnit.SECONDS);
        long endedAfter = millisSince(start);
        subscription.dispose();
        report("subscribeOn(boundedElastic)=" + offload
                + " | subscribe() returned after " + returnedAfter + " ms"
                + " | first element after "
                + (firstAt.get() == 0 ? "never" : (firstAt.get() - start) / 1_000_000L + " ms")
                + " | stream ended after " + (finished ? endedAfter + " ms" : "never")
                + " | error=" + failure.get());
        return failure.get() == null;
    }

    private Run run(String label, String question,
            UnaryOperator<GoogleGenAiChatOptions.Builder> change) throws IOException {
        GoogleGenAiChatOptions defaults = (GoogleGenAiChatOptions) chatModel.getOptions();
        GoogleGenAiChatOptions options =
                change.apply(defaults.mutate()).build();
        options = options.mutate().includeExtendedUsageMetadata(true).build();
        Prompt prompt = new Prompt(
                List.of(new SystemMessage(systemPrompt), new UserMessage(question)), options);

        Run run = null;
        long start = 0;
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            Run current = new Run();
            long startedAt = System.nanoTime();
            try {
                chatModel.stream(prompt)
                        .doOnNext(response -> current.add(response, millisSince(startedAt)))
                        .blockLast(Duration.ofSeconds(120));
            } catch (RuntimeException error) {
                current.error = describe(error);
            }
            run = current;
            start = startedAt;
            if (current.error == null || !current.error.startsWith("ServerException")
                    || attempt == ATTEMPTS) {
                break;
            }
            report(label + " | attempt " + attempt + " failed, retrying: " + current.error);
            pause(Duration.ofSeconds(20));
        }
        report(label
                + " | includeThoughts=" + options.getIncludeThoughts()
                + " maxOutputTokens=" + options.getMaxOutputTokens()
                + " | responses=" + run.responses
                + " mixedResponses=" + run.mixedResponses
                + " | thoughtParts=" + run.thoughtParts + " thoughtChars=" + run.thoughtChars
                + " | answerParts=" + run.answerParts + " answerChars=" + run.answerChars
                + " | inlineThoughtMarkup=" + run.inlineThoughtMarkup
                + " | finishReason=" + run.finishReason
                + " | tokens prompt=" + run.promptTokens + " completion=" + run.completionTokens
                + " thoughts=" + run.thoughtTokens
                + " | firstThoughtMs=" + run.firstThoughtMs + " firstAnswerMs=" + run.firstAnswerMs
                + " totalMs=" + millisSince(start)
                + " | error=" + run.error);
        return run;
    }

    /** Status codes and a redacted message. The key must never reach the report or the console. */
    private static String describe(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof ApiException api) {
                return api.getClass().getSimpleName() + " " + api.code() + " " + api.status()
                        + " " + redact(api.message());
            }
        }
        return error.getClass().getSimpleName();
    }

    private static String redact(String text) {
        String key = System.getenv("GOOGLE_API_KEY");
        return text == null ? "" : text.replace(key, "[redacted]").replaceAll("key=[^&\\s]+", "key=[redacted]");
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static void report(String line) throws IOException {
        System.out.println("[spike] " + line);
        Files.writeString(REPORT, line + System.lineSeparator(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000L;
    }

    private static final class Run {
        int responses;
        int mixedResponses;
        int thoughtParts;
        int answerParts;
        int thoughtChars;
        int answerChars;
        boolean inlineThoughtMarkup;
        String finishReason;
        Integer promptTokens;
        Integer completionTokens;
        Integer thoughtTokens;
        Long firstThoughtMs;
        Long firstAnswerMs;
        String error;
        private final StringBuilder answer = new StringBuilder();

        void add(ChatResponse response, long atMillis) {
            responses++;
            boolean sawThought = false;
            boolean sawAnswer = false;
            for (Generation generation : response.getResults()) {
                String reason = generation.getMetadata().getFinishReason();
                if (reason != null) {
                    finishReason = reason;
                }
                String text = generation.getOutput().getText();
                if (text == null || text.isEmpty()) {
                    continue;
                }
                if (Boolean.TRUE.equals(generation.getOutput().getMetadata().get("isThought"))) {
                    sawThought = true;
                    thoughtParts++;
                    thoughtChars += text.length();
                    firstThoughtMs = firstThoughtMs == null ? atMillis : firstThoughtMs;
                } else {
                    sawAnswer = true;
                    answerParts++;
                    answerChars += text.length();
                    firstAnswerMs = firstAnswerMs == null ? atMillis : firstAnswerMs;
                    answer.append(text);
                    inlineThoughtMarkup |= answer.indexOf("<thought") >= 0
                            || answer.indexOf("<thinking") >= 0
                            || answer.indexOf("<|channel") >= 0;
                }
            }
            mixedResponses += sawThought && sawAnswer ? 1 : 0;
            Usage usage = response.getMetadata().getUsage();
            if (usage != null && usage.getPromptTokens() != null && usage.getPromptTokens() > 0) {
                promptTokens = usage.getPromptTokens();
                completionTokens = usage.getCompletionTokens();
                if (usage instanceof GoogleGenAiUsage google) {
                    thoughtTokens = google.getThoughtsTokenCount();
                }
            }
        }
    }
}
