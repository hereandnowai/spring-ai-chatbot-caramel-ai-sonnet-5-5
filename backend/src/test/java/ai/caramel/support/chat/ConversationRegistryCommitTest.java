package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.Disposable;
import reactor.core.Disposables;

/**
 * The guard on the memory write at the end of a turn (feature 003, research R-3). The write runs on
 * a provider thread while New chat runs on a request thread, and a cleared conversation must never
 * come back.
 */
class ConversationRegistryCommitTest {

    private static final String ID = "11111111-1111-4111-8111-111111111111";

    private final ConversationRegistry registry = new ConversationRegistry(Clock.systemUTC());
    private final AtomicInteger writes = new AtomicInteger();

    @Test
    void runsTheWriteForTheAttachedCurrentTurn() {
        Disposable turn = beginTurn();

        assertThat(registry.commitTurn(ID, turn, writes::incrementAndGet)).isTrue();
        assertThat(writes).hasValue(1);
    }

    @Test
    void doesNotRunTheWriteAfterTheConversationIsRemoved() {
        Disposable turn = beginTurn();
        registry.remove(ID);

        assertThat(registry.commitTurn(ID, turn, writes::incrementAndGet)).isFalse();
        assertThat(writes).hasValue(0);
        assertThat(registry.isTracked(ID)).isFalse();
    }

    @Test
    void doesNotRunTheWriteForAnOlderTurn() {
        Disposable older = beginTurn();
        registry.endTurn(ID);
        beginTurn();

        assertThat(registry.commitTurn(ID, older, writes::incrementAndGet)).isFalse();
        assertThat(writes).hasValue(0);
    }

    @Test
    void newChatRacingTheWriteCannotLeaveItBehind() throws InterruptedException {
        Disposable turn = beginTurn();
        List<String> stored = new CopyOnWriteArrayList<>();
        CountDownLatch writeStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Thread writer = new Thread(() -> registry.commitTurn(ID, turn, () -> {
            writeStarted.countDown();
            await(release);
            stored.add("answer");
        }));
        // New chat: forget the conversation, then clear what is stored.
        Thread newChat = new Thread(() -> {
            registry.remove(ID);
            stored.clear();
        });

        writer.start();
        try {
            assertThat(writeStarted.await(5, TimeUnit.SECONDS)).isTrue();
            newChat.start();
            newChat.join(200);
            assertThat(newChat.isAlive()).as("New chat waits for the write in progress").isTrue();
        } finally {
            release.countDown();
        }
        writer.join(5000);
        newChat.join(5000);

        assertThat(writer.isAlive()).isFalse();
        assertThat(newChat.isAlive()).isFalse();
        assertThat(stored).isEmpty();
    }

    /** Claims a turn and registers a distinct cancel handle for it, as the service does. */
    private Disposable beginTurn() {
        assertThat(registry.tryBeginTurn(ID)).isTrue();
        Disposable turn = Disposables.single();
        registry.attachTurn(ID, turn);
        return turn;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("latch was not released");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
