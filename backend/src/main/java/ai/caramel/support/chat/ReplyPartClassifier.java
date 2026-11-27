package ai.caramel.support.chat;

import java.util.List;
import org.springframework.ai.chat.model.Generation;

/**
 * Turns provider generations into {@link ChatEvent.Thinking} and {@link ChatEvent.Token} events
 * (feature 003, research R-8). The implementation is chosen by
 * {@code support.reply.thinking.mode}.
 */
public interface ReplyPartClassifier {

    /** Returns a new session for one reply. */
    Session open();

    /** Classification state for one reply. */
    interface Session {

        /** Zero or more events for this generation, in order. */
        List<ChatEvent> classify(Generation generation);

        /** Events for any held-back text at the end of a completed stream. */
        List<ChatEvent> finish();
    }
}
