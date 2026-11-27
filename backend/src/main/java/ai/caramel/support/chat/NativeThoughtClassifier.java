package ai.caramel.support.chat;

import java.util.List;
import org.springframework.ai.chat.model.Generation;

/**
 * Reads native thought parts. The Google GenAI starter returns one generation per part and flags
 * reasoning with the {@code isThought} metadata entry (feature 003, research R-2). Text is passed
 * on, never logged or stored here.
 */
public final class NativeThoughtClassifier implements ReplyPartClassifier {

    private static final String IS_THOUGHT = "isThought";

    /** Each part is classified on its own, so a session holds no state and can be shared. */
    private static final Session SESSION = new Session() {

        @Override
        public List<ChatEvent> classify(Generation generation) {
            String text = generation.getOutput().getText();
            if (text == null || text.isEmpty()) {
                return List.of();
            }
            boolean thought = Boolean.TRUE.equals(generation.getOutput().getMetadata().get(IS_THOUGHT));
            return List.of(thought ? new ChatEvent.Thinking(text) : new ChatEvent.Token(text));
        }

        @Override
        public List<ChatEvent> finish() {
            return List.of();
        }
    };

    @Override
    public Session open() {
        return SESSION;
    }
}
