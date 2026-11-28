package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.caramel.support.TestcontainersConfiguration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * Constitution VI: a password is stored only as a slow, salted hash. It is never returned and never
 * logged.
 *
 * <p>The assertions compare booleans where a failure message would otherwise print a password or a
 * hash into the test output.
 */
@SpringBootTest(properties = "spring.ai.google.genai.api-key=test-key-not-real")
// A failing request is not printed: it would put the password into the test output.
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class PasswordStorageTest {

    private static final String HASH_PREFIX = "{argon2@SpringSecurity_v5_8}$argon2id$";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void twoAccountsWithTheSamePasswordStoreOnlyTwoDifferentHashes(CapturedOutput output) throws Exception {
        String password = "stored-only-as-a-hash-" + UUID.randomUUID();
        String firstEmail = randomEmail();
        String secondEmail = randomEmail();

        String firstResponse = register(firstEmail, password);
        String secondResponse = register(secondEmail, password);

        String firstHash = storedHash(firstEmail);
        String secondHash = storedHash(secondEmail);
        for (String hash : List.of(firstHash, secondHash)) {
            assertThat(hash.startsWith(HASH_PREFIX)).as("hash uses Argon2id").isTrue();
            assertThat(hash.contains(password)).as("hash contains the raw password").isFalse();
        }
        assertThat(firstHash.equals(secondHash)).as("same password, same hash (no salt)").isFalse();

        for (String email : List.of(firstEmail, secondEmail)) {
            Map<String, Object> row = row(email);
            row.forEach((column, value) -> assertThat(String.valueOf(value).contains(password))
                    .as("column %s contains the password", column)
                    .isFalse());
        }

        for (String response : List.of(firstResponse, secondResponse)) {
            assertThat(response.contains(password)).as("response contains the password").isFalse();
            assertThat(response.contains(firstHash) || response.contains(secondHash))
                    .as("response contains a hash")
                    .isFalse();
            assertThat(response.contains("argon2")).as("response mentions the hash").isFalse();
        }

        // The sign-up line proves the log was captured, so the absences below mean something.
        assertThat(output.getAll().contains("sign-up userId=")).as("sign-up was logged").isTrue();
        assertThat(output.getAll().contains(password)).as("log contains the password").isFalse();
        assertThat(output.getAll().contains(firstHash) || output.getAll().contains(secondHash))
                .as("log contains a hash")
                .isFalse();
    }

    /** Signs up and returns the response body. */
    private String register(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", email, "password", password))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String storedHash(String email) {
        return jdbc.sql("select password_hash from users where email = :email")
                .param("email", email)
                .query(String.class)
                .single();
    }

    /** Every column of the account's row. */
    private Map<String, Object> row(String email) {
        return jdbc.sql("select * from users where email = :email")
                .param("email", email)
                .query()
                .singleRow();
    }

    private static String randomEmail() {
        return "storage-" + UUID.randomUUID() + "@example.com";
    }
}
