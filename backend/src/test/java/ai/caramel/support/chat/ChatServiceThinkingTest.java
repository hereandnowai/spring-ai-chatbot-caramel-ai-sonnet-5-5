package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ai.caramel.support.TestSettings;
import ai.caramel.support.config.SupportProperties;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

/**
 * Thinking and answer handling in {@link ChatService} (feature 003): routing of provider parts into
 * events, answer-only conversation memory, the off switch, and no thinking in the logs. The client
 * has no memory advisor, because the service owns memory. Uses a stub model, so it needs no network
 * and no key.
 */
@ExtendWith(OutputCaptureExtension.class)
class ChatServiceThinkingTest {

    private static final String CONVERSATION = UUID.randomUUID().toString();

    private ChatModel chatModel;
    private ChatMemory memory;
    private ChatService service;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class);
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        memory = MessageWindowChatMemory.builder().maxMessages(40).build();
        service = service(TestSettings.withReplyLimits(Duration.ofSeconds(5), Duration.ofSeconds(10)));
    }

    // Routing (research R-2)

    @Test
    void thoughtAndAnswerInTheSameResponseAreSeparated() {
        modelReturns(response(thought("t"), answer("a")));

        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .expectNext(new ChatEvent.Thinking("t"))
                .expectNext(new ChatEvent.Token("a"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    @Test
    void thoughtAndAnswerInSeparateResponsesAreSeparated() {
        modelReturns(response(thought("t")), response(answer("a")));

        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .expectNext(new ChatEvent.Thinking("t"))
                .expectNext(new ChatEvent.Token("a"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    @Test
    void lateThinkingKeepsItsPlaceInTheStream() {
        modelReturns(response(answer("a1")), response(thought("t")), response(answer("a2")));

        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .expectNext(new ChatEvent.Token("a1"))
                .expectNext(new ChatEvent.Thinking("t"))
                .expectNext(new ChatEvent.Token("a2"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    @Test
    void emptyTextGenerationsEmitNothing() {
        modelReturns(response(thought(""), answer("")), response(answer("a")), response(answer("")));

        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .expectNext(new ChatEvent.Token("a"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    // Timeouts and threading (research R-4, R-5)

    @Test
    void thinkingAloneMeetsTheFirstOutputTimeout() {
        service = service(TestSettings.withReplyLimits(Duration.ofMillis(300), Duration.ofSeconds(3)));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.concat(
                Flux.just(response(thought("t"))),
                Flux.just(response(answer("a"))).delayElements(Duration.ofMillis(600))));

        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .expectNext(new ChatEvent.Thinking("t"))
                .expectNext(new ChatEvent.Token("a"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    @Test
    void aBlockingModelDoesNotBlockTheSubscribingThread() {
        // Like the Google SDK stream, this stub blocks whichever thread subscribes to it.
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.<ChatResponse>create(sink -> {
            pause(Duration.ofMillis(3000));
            sink.next(response(answer("a")));
            sink.complete();
        }));

        long start = System.nanoTime();
        Disposable subscription = service.stream(CONVERSATION, "hi").subscribe();
        Duration subscribeTook = Duration.ofNanos(System.nanoTime() - start);
        subscription.dispose();

        assertThat(subscribeTook).isLessThan(Duration.ofMillis(1500));
    }

    // Answer-only memory (research R-3)

    @Test
    void onlyTheQuestionAndTheAnswerAreStoredBeforeDoneArrives() {
        modelReturns(
                response(thought("plan one")),
                response(answer("Part one. ")),
                response(thought("plan two")),
                response(answer("Part two.")));

        StepVerifier.create(service.stream(CONVERSATION, "why 429?"))
                .expectNext(new ChatEvent.Thinking("plan one"))
                .expectNext(new ChatEvent.Token("Part one. "))
                .expectNext(new ChatEvent.Thinking("plan two"))
                .expectNext(new ChatEvent.Token("Part two."))
                .assertNext(event -> {
                    assertThat(event).isEqualTo(new ChatEvent.Done());
                    // A client may send the next message as soon as it sees Done.
                    List<Message> stored = memory.get(CONVERSATION);
                    assertThat(stored)
                            .extracting(Message::getMessageType, Message::getText)
                            .containsExactly(
                                    tuple(MessageType.USER, "why 429?"),
                                    tuple(MessageType.ASSISTANT, "Part one. Part two."));
                    assertThat(stored.get(0)).isInstanceOf(UserMessage.class);
                    assertThat(stored.get(1)).isInstanceOf(AssistantMessage.class);
                })
                .verifyComplete();
    }

    @Test
    void aFollowUpSendsEarlierAnswersButNoEarlierThinking() {
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(response(thought("secret plan")), response(answer("a1"))),
                Flux.just(response(answer("a2"))));

        service.stream(CONVERSATION, "q1").blockLast();
        service.stream(CONVERSATION, "q2").blockLast();

        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).stream(prompts.capture());
        List<Message> sent = prompts.getAllValues().get(1).getInstructions();
        assertThat(sent)
                .extracting(Message::getMessageType, Message::getText)
                .containsExactly(
                        tuple(MessageType.SYSTEM, "system rules"),
                        tuple(MessageType.USER, "q1"),
                        tuple(MessageType.ASSISTANT, "a1"),
                        tuple(MessageType.USER, "q2"));
        assertThat(sent).extracting(Message::getText).noneMatch(text -> text.contains("secret plan"));
    }

    @Test
    void aFailedTurnLeavesMemoryUnchangedAndFreesTheConversation() {
        seedMemory();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.concat(Flux.just(response(thought("t"))), Flux.error(new IOException("dropped"))),
                Flux.just(response(answer("a2"))));

        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .expectNext(new ChatEvent.Thinking("t"))
                .assertNext(event -> assertThat(((ChatEvent.Failed) event).failure().code())
                        .isEqualTo(ChatErrorCode.PROVIDER_UNAVAILABLE))
                .verifyComplete();

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    @Test
    void aCancelledTurnLeavesMemoryUnchangedAndFreesTheConversation() {
        seedMemory();
        Sinks.Many<ChatResponse> model = Sinks.many().unicast().onBackpressureBuffer();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                model.asFlux(),
                Flux.just(response(answer("a2"))));

        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .then(() -> model.tryEmitNext(response(thought("t"))))
                .expectNext(new ChatEvent.Thinking("t"))
                .thenCancel()
                .verify(Duration.ofSeconds(5));

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    // Thinking switched off (research R-5 and R-7)

    @Test
    void withThinkingOffThoughtPartsAreNotEmitted() {
        service = thinkingOffService(Duration.ofSeconds(5), Duration.ofSeconds(10));
        // The model thinks even when thoughts are not requested (research R-1).
        modelReturns(
                response(thought("t1"), answer("a1")),
                response(thought("t2")),
                response(answer("a2")));

        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .expectNext(new ChatEvent.Token("a1"))
                .expectNext(new ChatEvent.Token("a2"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    @Test
    void withThinkingOffTheRequestAsksForNoThoughtsAndKeepsTheOtherOptions() {
        service = thinkingOffService(Duration.ofSeconds(5), Duration.ofSeconds(10));
        modelReturns(response(answer("a")));

        service.stream(CONVERSATION, "hi").blockLast();

        GoogleGenAiChatOptions sent = sentOptions();
        assertThat(sent.getIncludeThoughts()).isEqualTo(Boolean.FALSE);
        assertThat(sent.getModel()).isEqualTo("gemma-4-26b-a4b-it");
        assertThat(sent.getTemperature()).isEqualTo(0.3);
        assertThat(sent.getMaxOutputTokens()).isEqualTo(2048);
    }

    @Test
    void withThinkingOnTheRequestDoesNotSwitchThoughtsOff() {
        when(chatModel.getOptions()).thenReturn(googleOptions());
        service = service(TestSettings.withThinking(true, Duration.ofSeconds(5), Duration.ofSeconds(10)));
        modelReturns(response(answer("a")));

        service.stream(CONVERSATION, "hi").blockLast();

        assertThat(sentOptions().getIncludeThoughts()).isNotEqualTo(Boolean.FALSE);
    }

    @Test
    void withThinkingOffDroppedThoughtsStillMeetTheFirstOutputTimeout() {
        service = thinkingOffService(Duration.ofMillis(300), Duration.ofSeconds(3));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.concat(
                Flux.just(response(thought("t"))),
                Flux.just(response(answer("a"))).delayElements(Duration.ofMillis(600))));

        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .expectNext(new ChatEvent.Token("a"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    @Test
    void withThinkingOffAFailureAfterOnlyThoughtsIsTheFirstEvent() {
        service = thinkingOffService(Duration.ofSeconds(5), Duration.ofSeconds(10));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.concat(Flux.just(response(thought("t"))), Flux.error(new IOException("dropped"))));

        // A provider failure as the first event is still answered with HTTP 503 (contract S7).
        StepVerifier.create(service.stream(CONVERSATION, "hi"))
                .assertNext(event -> {
                    assertThat(event).isInstanceOf(ChatEvent.Failed.class);
                    assertThat(((ChatEvent.Failed) event).failure().code())
                            .isEqualTo(ChatErrorCode.PROVIDER_UNAVAILABLE);
                })
                .verifyComplete();
    }

    @Test
    void withThinkingOffMemoryHoldsOnlyQuestionsAndAnswers() {
        service = thinkingOffService(Duration.ofSeconds(5), Duration.ofSeconds(10));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(response(thought("plan one")), response(answer("a1"))),
                Flux.concat(
                        Flux.just(response(thought("plan two"))),
                        Flux.error(new IOException("dropped"))),
                Flux.just(response(thought("plan three")), response(answer("a2"))));

        service.stream(CONVERSATION, "q1").blockLast();
        assertThat(service.stream(CONVERSATION, "q2").blockLast())
                .isInstanceOf(ChatEvent.Failed.class);
        // The retry of the failed question.
        service.stream(CONVERSATION, "q2").blockLast();

        assertThat(memory.get(CONVERSATION))
                .extracting(Message::getMessageType, Message::getText)
                .containsExactly(
                        tuple(MessageType.USER, "q1"),
                        tuple(MessageType.ASSISTANT, "a1"),
                        tuple(MessageType.USER, "q2"),
                        tuple(MessageType.ASSISTANT, "a2"));
    }

    // Failed replies (research R-9, contract S5, spec FR-034)

    @Test
    void aReplyWithOnlyThoughtsFails() {
        seedMemory();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(response(thought("t"))),
                Flux.just(response(answer("a2"))));

        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .expectNext(new ChatEvent.Thinking("t"))
                .assertNext(event -> assertFailed(event, ChatErrorCode.INTERNAL_ERROR))
                .verifyComplete();

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    @Test
    void anEmptyCompletionFails() {
        seedMemory();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.empty(),
                Flux.just(response(answer("a2"))));

        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .assertNext(event -> assertFailed(event, ChatErrorCode.INTERNAL_ERROR))
                .verifyComplete();

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    @Test
    void aWhitespaceOnlyAnswerFails() {
        seedMemory();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(response(answer("  ")), response(answer("\n\t"))),
                Flux.just(response(answer("a2"))));

        // The chunks were already sent as they arrived; the turn still ends in an error, not Done.
        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .expectNext(new ChatEvent.Token("  "))
                .expectNext(new ChatEvent.Token("\n\t"))
                .assertNext(event -> assertFailed(event, ChatErrorCode.INTERNAL_ERROR))
                .verifyComplete();

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    @Test
    void withThinkingOffAReplyWithOnlyThoughtsFails() {
        service = thinkingOffService(Duration.ofSeconds(5), Duration.ofSeconds(10));
        seedMemory();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(response(thought("t"))),
                Flux.just(response(answer("a2"))));

        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .assertNext(event -> assertFailed(event, ChatErrorCode.INTERNAL_ERROR))
                .verifyComplete();

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    @Test
    void aProviderFailureAfterThinkingEndsInThatError() {
        seedMemory();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.concat(
                        Flux.just(response(thought("t1")), response(thought("t2"))),
                        Flux.error(new IOException("dropped"))),
                Flux.just(response(answer("a2"))));

        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .expectNext(new ChatEvent.Thinking("t1"))
                .expectNext(new ChatEvent.Thinking("t2"))
                .assertNext(event -> assertFailed(event, ChatErrorCode.PROVIDER_UNAVAILABLE))
                .verifyComplete();

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    @Test
    void aTimeoutDuringThinkingEndsInATimeout() {
        service = service(TestSettings.withReplyLimits(Duration.ofSeconds(5), Duration.ofMillis(300)));
        seedMemory();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.concat(Flux.just(response(thought("t"))), Flux.never()),
                Flux.just(response(answer("a2"))));

        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .expectNext(new ChatEvent.Thinking("t"))
                .assertNext(event -> assertFailed(event, ChatErrorCode.TIMEOUT))
                .expectComplete()
                .verify(Duration.ofSeconds(5));

        assertMemoryIsAsSeeded();
        assertNextTurnIsAccepted();
    }

    // Privacy (spec SC-002, FR-020)

    @Test
    void thinkingNeverReachesTheLogs(CapturedOutput output) {
        String canary = "CANARY-THOUGHT-31337";
        Sinks.Many<ChatResponse> cancelled = Sinks.many().unicast().onBackpressureBuffer();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(response(thought(canary)), response(answer("a1"))),
                Flux.concat(Flux.just(response(thought(canary))), Flux.error(new IOException("dropped"))),
                cancelled.asFlux());

        // One successful turn.
        StepVerifier.create(service.stream(CONVERSATION, "q1"))
                .expectNext(new ChatEvent.Thinking(canary))
                .expectNext(new ChatEvent.Token("a1"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
        // One failed turn.
        StepVerifier.create(service.stream(CONVERSATION, "q2"))
                .expectNext(new ChatEvent.Thinking(canary))
                .expectNextMatches(event -> event instanceof ChatEvent.Failed)
                .verifyComplete();
        // One cancelled turn.
        StepVerifier.create(service.stream(CONVERSATION, "q3"))
                .then(() -> cancelled.tryEmitNext(response(thought(canary))))
                .expectNext(new ChatEvent.Thinking(canary))
                .thenCancel()
                .verify(Duration.ofSeconds(5));

        assertThat(output.getAll()).doesNotContain(canary);
    }

    private static void assertFailed(ChatEvent event, ChatErrorCode code) {
        assertThat(event).isInstanceOf(ChatEvent.Failed.class);
        assertThat(((ChatEvent.Failed) event).failure().code()).isEqualTo(code);
    }

    private void seedMemory() {
        memory.add(CONVERSATION, List.of(
                new UserMessage("earlier question"), new AssistantMessage("earlier answer")));
    }

    private void assertMemoryIsAsSeeded() {
        assertThat(memory.get(CONVERSATION))
                .extracting(Message::getMessageType, Message::getText)
                .containsExactly(
                        tuple(MessageType.USER, "earlier question"),
                        tuple(MessageType.ASSISTANT, "earlier answer"));
    }

    /** A conversation still marked busy would throw {@link ConversationBusyException} here. */
    private void assertNextTurnIsAccepted() {
        StepVerifier.create(service.stream(CONVERSATION, "q2"))
                .expectNext(new ChatEvent.Token("a2"))
                .expectNext(new ChatEvent.Done())
                .verifyComplete();
    }

    private ChatService service(SupportProperties settings) {
        ChatClient client = ChatClient.builder(chatModel).defaultSystem("system rules").build();
        return new ChatService(client, memory, new ChatErrorMapper(),
                new ConversationRegistry(Clock.systemUTC()), settings, new NativeThoughtClassifier());
    }

    /** A service with thinking switched off, on a model that has provider-specific options. */
    private ChatService thinkingOffService(Duration firstToken, Duration deadline) {
        when(chatModel.getOptions()).thenReturn(googleOptions());
        return service(TestSettings.withThinking(false, firstToken, deadline));
    }

    private static GoogleGenAiChatOptions googleOptions() {
        return GoogleGenAiChatOptions.builder()
                .model("gemma-4-26b-a4b-it")
                .temperature(0.3)
                .maxOutputTokens(2048)
                .build();
    }

    /** The options of the one request sent to the model. */
    private GoogleGenAiChatOptions sentOptions() {
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(prompt.capture());
        return (GoogleGenAiChatOptions) prompt.getValue().getOptions();
    }

    private void modelReturns(ChatResponse... responses) {
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.fromArray(responses));
    }

    private static ChatResponse response(Generation... generations) {
        return new ChatResponse(List.of(generations));
    }

    private static Generation thought(String text) {
        return new Generation(AssistantMessage.builder()
                .content(text)
                .properties(Map.of("isThought", true))
                .build());
    }

    private static Generation answer(String text) {
        return new Generation(new AssistantMessage(text));
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
