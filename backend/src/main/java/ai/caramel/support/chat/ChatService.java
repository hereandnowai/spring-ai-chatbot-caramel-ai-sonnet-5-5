package ai.caramel.support.chat;

import ai.caramel.support.config.SupportProperties;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.reactivestreams.Subscription;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.stereotype.Service;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Service layer: runs one customer turn through the support {@link ChatClient} and returns the
 * reply as a stream of {@link ChatEvent}s. Nothing is sent to the model until the returned
 * {@link Flux} is subscribed.
 *
 * <p>The service owns conversation memory. It sends the stored history with each message and, only
 * after a turn succeeds, stores the question and the answer text. Thinking is passed on to the
 * caller, unless {@code support.reply.thinking.enabled} is false, and is never accumulated, stored,
 * or logged (feature 003, research R-3, R-7 and R-10).
 */
@Service
public class ChatService {

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final ChatErrorMapper errorMapper;
    private final ConversationRegistry conversations;
    private final SupportProperties.Reply replyLimits;
    private final ReplyPartClassifier classifier;

    public ChatService(
            ChatClient chatClient,
            ChatMemory chatMemory,
            ChatErrorMapper errorMapper,
            ConversationRegistry conversations,
            SupportProperties properties,
            ReplyPartClassifier classifier) {
        this.chatClient = chatClient;
        this.chatMemory = chatMemory;
        this.errorMapper = errorMapper;
        this.conversations = conversations;
        this.replyLimits = properties.reply();
        this.classifier = classifier;
    }

    /**
     * Streams the reply to one message in the given conversation, using that conversation's memory.
     *
     * <p>Memory is written once, when the reply completes, and before {@link ChatEvent.Done} is
     * emitted. A turn that fails, times out, or is cancelled writes nothing, so a failed user
     * message is not recorded and a retry does not duplicate it.
     *
     * @throws ConversationBusyException synchronously, before any streaming, if a turn is already
     *     in flight for this conversation. The controller maps this to HTTP 409.
     */
    public Flux<ChatEvent> stream(String conversationId, String message) {
        if (!conversations.tryBeginTurn(conversationId)) {
            throw new ConversationBusyException();
        }
        // This turn's cancel handle. It also identifies the turn when memory is written.
        AtomicReference<Subscription> upstream = new AtomicReference<>();
        Disposable turn = () -> {
            Subscription subscription = upstream.get();
            if (subscription != null) {
                subscription.cancel();
            }
        };

        // Everything after the claim runs inside the chain, so any failure still ends the turn.
        return Flux.defer(() -> reply(conversationId, message, turn))
                .onErrorResume(error -> Flux.just(new ChatEvent.Failed(errorMapper.map(error))))
                .doOnSubscribe(subscription -> {
                    upstream.set(subscription);
                    conversations.attachTurn(conversationId, turn);
                })
                // doOnTerminate and doOnCancel run before the terminal signal reaches the caller.
                // doFinally would run after it, so a caller that starts the next turn as soon as
                // the reply completes could still see the turn as in flight.
                .doOnTerminate(() -> conversations.endTurn(conversationId))
                .doOnCancel(() -> conversations.endTurn(conversationId));
    }

    /** The model call for one claimed turn, ending in {@link ChatEvent.Done} or an error. */
    private Flux<ChatEvent> reply(String conversationId, String message, Disposable turn) {
        List<Message> history = List.copyOf(chatMemory.get(conversationId));
        ReplyPartClassifier.Session session = classifier.open();
        StringBuilder answer = new StringBuilder();
        boolean thinkingEnabled = replyLimits.thinking().enabled();

        ChatClient.ChatClientRequestSpec request = chatClient.prompt()
                .messages(history)
                .user(message);
        if (!thinkingEnabled) {
            // Merged over the configured options. The model thinks anyway, so the filter below
            // is what keeps thinking from the caller (research R-1 and R-7).
            request.options(GoogleGenAiChatOptions.builder().includeThoughts(false));
        }

        return request
                .stream()
                .chatResponse()
                // The provider SDK stream blocks the thread that subscribes to it, so move that
                // off the request thread. Keep this directly after chatResponse() (research R-4).
                .subscribeOn(Schedulers.boundedElastic())
                // Every generation, not only the first: thought and answer parts can share one
                // response (research R-2).
                .concatMapIterable(ChatResponse::getResults)
                .concatMapIterable(session::classify)
                .concatWith(Flux.defer(() -> Flux.fromIterable(session.finish())))
                // First-output deadline, met by thinking or answer text (spec FR-015, research
                // R-5). Later events have no per-item limit.
                .timeout(Mono.delay(replyLimits.firstTokenTimeout()), ignored -> Mono.never())
                // Overall deadline for the whole reply.
                .takeUntilOther(Mono.delay(replyLimits.deadline())
                        .then(Mono.error(() -> new ChatFailureException(ChatErrorCode.TIMEOUT))))
                // Only answer text is remembered. Thinking is never accumulated.
                .doOnNext(event -> {
                    if (event instanceof ChatEvent.Token token) {
                        answer.append(token.text());
                    }
                })
                // Drops thinking when it is switched off. Keep this after both deadlines: filtered
                // earlier, a healthy reply that is still thinking would time out (research R-5).
                .filter(event -> thinkingEnabled || !(event instanceof ChatEvent.Thinking))
                // Reached only if the stream completed normally.
                .concatWith(Mono.fromSupplier(() -> {
                    // A reply with no answer text is a failure, with thinking on or off, and is
                    // never remembered (spec FR-034, research R-9).
                    if (answer.toString().isBlank()) {
                        throw new ChatFailureException(ChatErrorCode.INTERNAL_ERROR);
                    }
                    conversations.commitTurn(conversationId, turn,
                            () -> remember(conversationId, message, answer.toString()));
                    return new ChatEvent.Done();
                }));
    }

    /**
     * New chat: cancels any in-flight turn, forgets the conversation, and clears its memory.
     * Clearing an unknown id is a no-op.
     *
     * <p>Order matters. {@code remove} cancels the in-flight turn, and after it that turn can no
     * longer write. A write that happened first is cleared here, so nothing comes back.
     */
    public void clear(String conversationId) {
        conversations.remove(conversationId);
        chatMemory.clear(conversationId);
    }

    /** Appends one successful turn in a single call, so the window never holds half a turn. */
    private void remember(String conversationId, String question, String answer) {
        chatMemory.add(conversationId, List.of(
                new UserMessage(question),
                AssistantMessage.builder().content(answer).build()));
    }
}
