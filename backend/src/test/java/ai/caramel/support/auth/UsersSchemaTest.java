package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import ai.caramel.support.TestcontainersConfiguration;
import java.sql.Timestamp;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The {@code users} table that the Flyway migrations create (feature 002, data-model.md, User). The
 * database is shared by the whole test run, so every row uses a random address.
 */
@SpringBootTest(properties = "spring.ai.google.genai.api-key=test-key-not-real")
@Import(TestcontainersConfiguration.class)
class UsersSchemaTest {

    @Autowired
    private JdbcClient jdbc;

    @Test
    void usersTableHasExactlyTheColumnsOfTheDataModel() {
        var columns = jdbc.sql("""
                        select column_name, data_type, character_maximum_length, is_nullable
                        from information_schema.columns
                        where table_schema = current_schema() and table_name = 'users'
                        order by ordinal_position
                        """)
                .query()
                .listOfRows();

        assertThat(columns)
                .extracting(
                        row -> row.get("column_name"),
                        row -> row.get("data_type"),
                        row -> row.get("character_maximum_length"),
                        row -> row.get("is_nullable"))
                .containsExactly(
                        tuple("id", "uuid", null, "NO"),
                        tuple("email", "character varying", 254, "NO"),
                        tuple("password_hash", "text", null, "NO"),
                        tuple("created_at", "timestamp with time zone", null, "NO"));
    }

    @Test
    void idIsThePrimaryKey() {
        var keyColumns = jdbc.sql("""
                        select k.column_name
                        from information_schema.table_constraints c
                        join information_schema.key_column_usage k
                          on k.constraint_name = c.constraint_name and k.table_schema = c.table_schema
                        where c.table_schema = current_schema() and c.table_name = 'users'
                          and c.constraint_type = 'PRIMARY KEY'
                        """)
                .query(String.class)
                .list();

        assertThat(keyColumns).containsExactly("id");
    }

    @Test
    void createdAtIsFilledByTheDatabase() {
        UUID id = UUID.randomUUID();
        insert(id, randomEmail());

        Timestamp createdAt = jdbc.sql("select created_at from users where id = :id")
                .param("id", id)
                .query(Timestamp.class)
                .single();

        assertThat(createdAt).isNotNull();
    }

    @Test
    void addressesThatDifferOnlyInCaseAreOneAccount() {
        String email = randomEmail();
        insert(UUID.randomUUID(), email);

        assertThatThrownBy(() -> insert(UUID.randomUUID(), email.toUpperCase(Locale.ROOT)))
                .isInstanceOf(DuplicateKeyException.class);
    }

    private void insert(UUID id, String email) {
        jdbc.sql("insert into users (id, email, password_hash) values (:id, :email, :hash)")
                .param("id", id)
                .param("email", email)
                .param("hash", "not-a-real-hash")
                .update();
    }

    private static String randomEmail() {
        return "x-" + UUID.randomUUID() + "@example.com";
    }
}
