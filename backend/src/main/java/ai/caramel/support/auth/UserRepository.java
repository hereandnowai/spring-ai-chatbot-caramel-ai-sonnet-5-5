package ai.caramel.support.auth;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * User accounts in the {@code users} table (feature 002, data-model.md). Parameterized SQL only.
 */
@Repository
public class UserRepository {

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores a new account. Throws {@link org.springframework.dao.DuplicateKeyException} when an
     * account already has this address in any letter case.
     */
    public void insert(UUID id, String email, String passwordHash) {
        jdbc.sql("insert into users (id, email, password_hash) values (:id, :email, :passwordHash)")
                .param("id", id)
                .param("email", email)
                .param("passwordHash", passwordHash)
                .update();
    }

    /** Finds an account by address, ignoring letter case. */
    public Optional<StoredUser> findByEmail(String email) {
        // lower(email) on the left matches the unique index, so the lookup uses it.
        return jdbc.sql("select id, email, password_hash from users where lower(email) = :email")
                .param("email", email.toLowerCase(Locale.ROOT))
                .query((row, rowNumber) -> new StoredUser(
                        row.getObject("id", UUID.class),
                        row.getString("email"),
                        row.getString("password_hash")))
                .optional();
    }

    /** One account row. */
    public record StoredUser(UUID id, String email, String passwordHash) {

        /** The id only, so that neither the address nor the hash can reach a log by accident. */
        @Override
        public String toString() {
            return "StoredUser[id=" + id + "]";
        }
    }
}
