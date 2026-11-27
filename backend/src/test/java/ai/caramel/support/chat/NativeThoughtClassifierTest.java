package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.Generation;

/** Routing of provider generations into thinking and answer events (data-model.md table). */
class NativeThoughtClassifierTest {

    private final ReplyPartClassifier.Session session = new NativeThoughtClassifier().open();

    @Test
    void thoughtGenerationBecomesThinking() {
        assertThat(session.classify(thought("t"))).containsExactly(new ChatEvent.Thinking("t"));
    }

    @Test
    void generationWithoutThoughtMetadataBecomesToken() {
        assertThat(session.classify(new Generation(new AssistantMessage("a"))))
                .containsExactly(new ChatEvent.Token("a"));
    }

    @Test
    void isThoughtFalseBecomesToken() {
        assertThat(session.classify(generation("a", false))).containsExactly(new ChatEvent.Token("a"));
    }

    @Test
    void whitespaceOnlyThoughtIsKept() {
        assertThat(session.classify(thought("\n"))).containsExactly(new ChatEvent.Thinking("\n"));
    }

    @Test
    void emptyTextEmitsNothing() {
        assertThat(session.classify(thought(""))).isEmpty();
        assertThat(session.classify(new Generation(new AssistantMessage("")))).isEmpty();
    }

    @Test
    void nullTextEmitsNothing() {
        Generation noText = new Generation(AssistantMessage.builder().content(null).build());

        assertThat(noText.getOutput().getText()).isNull();
        assertThat(session.classify(noText)).isEmpty();
    }

    @Test
    void finishEmitsNothing() {
        session.classify(thought("t"));

        List<ChatEvent> held = session.finish();

        assertThat(held).isEmpty();
    }

    private static Generation thought(String text) {
        return generation(text, true);
    }

    private static Generation generation(String text, boolean isThought) {
        return new Generation(AssistantMessage.builder()
                .content(text)
                .properties(Map.of("isThought", isThought))
                .build());
    }
}
