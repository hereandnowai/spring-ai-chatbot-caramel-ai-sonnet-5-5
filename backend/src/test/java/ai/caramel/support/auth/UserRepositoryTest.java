package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ai.caramel.support.TestcontainersConfiguration;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;

/**
 * Account storage (feature 002, data-model.md, Access). The database is shared by the whole test
 * run, so every test uses a random address.
 */
@SpringBootTest(properties = "spring.ai.google.genai.api-key=test-key-not-real")
@Import(TestcontainersConfiguration.class)
class UserRepositoryTest {

    private static final String HASH = "{test}stored-hash-value";

    @Autowired
    private UserRepository users;

    @Test
    void anInsertedAccountIsFoundByItsEmail() {
        UUID id = UUID.randomUUID();
        String email = randomEmail();

        users.insert(id, email, HASH);

        assertThat(users.findByEmail(email)).contains(new UserRepository.StoredUser(id, email, HASH));
    }

    @Test
    void theLookupIgnoresTheCaseOfTheInput() {
        UUID id = UUID.randomUUID();
        String email = randomEmail();
        users.insert(id, email, HASH);

        assertThat(users.findByEmail(email.toUpperCase(Locale.ROOT)))
                .map(UserRepository.StoredUser::id)
                .contains(id);
    }

    @Test
    void anUnknownEmailGivesAnEmptyResult() {
        assertThat(users.findByEmail(randomEmail())).isEmpty();
    }

    @Test
    void aSecondAccountDifferingOnlyInCaseIsRefused() {
        String email = randomEmail();
        users.insert(UUID.randomUUID(), email, HASH);

        assertThatThrownBy(() -> users.insert(UUID.randomUUID(), email.toUpperCase(Locale.ROOT), HASH))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void theStoredUserPrintsNeitherTheHashNorTheEmail() {
        UUID id = UUID.randomUUID();
        String email = randomEmail();

        String printed = new UserRepository.StoredUser(id, email, HASH).toString();

        assertThat(printed).contains(id.toString()).doesNotContain(HASH).doesNotContain(email);
    }

    private static String randomEmail() {
        return "repo-" + UUID.randomUUID() + "@example.com";
    }
}
