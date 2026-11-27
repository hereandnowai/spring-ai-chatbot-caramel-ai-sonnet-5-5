package ai.caramel.support.chat;

/**
 * One event in a streamed reply. The controller maps these to SSE events named {@code thinking},
 * {@code token}, {@code done}, and {@code error} (contracts/sse-events.md). A stream is any number
 * of {@link Thinking} and {@link Token} events, in provider order, then exactly one terminal event.
 */
public sealed interface ChatEvent {

    /**
     * A chunk of the model's reasoning, never part of the answer. Non-empty; may be whitespace
     * only, to keep line breaks. Never emitted when thinking is off.
     */
    record Thinking(String text) implements ChatEvent {}

    /** A chunk of answer text, in arrival order. Non-empty; never carries thinking. */
    record Token(String text) implements ChatEvent {}

    /** The reply completed normally. */
    record Done() implements ChatEvent {}

    /** The reply ended abnormally. No {@link Done} follows. */
    record Failed(ChatFailure failure) implements ChatEvent {}
}
