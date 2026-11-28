package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.caramel.support.TestcontainersConfiguration;
import ai.caramel.support.chat.ChatErrorCode;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code POST /api/auth/register} (contracts/auth-api.openapi.yaml): a valid sign-up creates one
 * account and signs it in; a refused one creates nothing.
 */
@SpringBootTest(properties = "spring.ai.google.genai.api-key=test-key-not-real")
// A failing request is not printed: it would put the password into the test output.
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(TestcontainersConfiguration.class)
class AuthControllerTest {

    private static final String PASSWORD = "mwqzkvtrbhxy-sign-up";
    private static final String INVALID = "Check your email and password and try again.";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private UserRepository users;

    @MockitoBean
    private ChatModel chatModel;

    // --- A valid sign-up -------------------------------------------------------------------

    @Test
    void aValidSignUpCreatesTheAccountAndAnswersWithTheUser() throws Exception {
        String local = "ana." + UUID.randomUUID();

        MvcResult result = register("  " + local.toUpperCase() + "@Example.COM  ", PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.email").value(local + "@example.com"))
                .andReturn();

        Map<?, ?> body = objectMapper.readValue(result.getResponse().getContentAsString(), Map.class);
        assertThat(body.keySet().stream().map(String::valueOf)).containsExactlyInAnyOrder("id", "email");
        UUID storedId = jdbc.sql("select id from users where email = :email")
                .param("email", local + "@example.com")
                .query(UUID.class)
                .single();
        assertThat(body.get("id")).isEqualTo(storedId.toString());
    }

    @Test
    void aValidSignUpSignsTheUserInWithoutKeepingThePasswordHash() throws Exception {
        String email = randomEmail();

        MvcResult result = register(email, PASSWORD).andExpect(status().isCreated()).andReturn();

        HttpSession session = result.getRequest().getSession(false);
        assertThat(session).as("session after sign-up").isNotNull();
        SecurityContext context = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(context).as("security context in the session").isNotNull();
        Authentication authentication = context.getAuthentication();
        assertThat(authentication.isAuthenticated()).isTrue();
        // Booleans, so that a failure cannot print a password or a hash.
        assertThat(authentication.getCredentials() == null).as("no credentials kept").isTrue();
        assertThat(authentication.getPrincipal()).isInstanceOfSatisfying(AuthenticatedUser.class, user -> {
            assertThat(user.email()).isEqualTo(email);
            assertThat(user.getPassword() == null).as("password hash erased").isTrue();
        });
        assertThat(session.getAttribute("signedInAt")).isInstanceOf(Instant.class);
    }

    @Test
    void anEmailOfExactly254CharactersIsAccepted() throws Exception {
        String email = emailOfLength(254);

        register(email, PASSWORD).andExpect(status().isCreated());

        assertThat(accountsFor(email)).isEqualTo(1);
    }

    // --- Missing or malformed input ----------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void aBlankEmailIsRefused(String email) throws Exception {
        assertRefusedField(body(email, PASSWORD), "email", "Enter your email address.");
    }

    @Test
    void aMissingEmailIsRefused() throws Exception {
        assertRefusedField(body(null, PASSWORD), "email", "Enter your email address.");
    }

    @Test
    void aMissingPasswordIsRefused() throws Exception {
        assertRefusedField(body(randomEmail(), null), "password", "Enter your password.");
    }

    @Test
    void anEmptyPasswordIsRefusedAsMissing() throws Exception {
        assertRefusedField(body(randomEmail(), ""), "password", "Enter your password.");
    }

    @Test
    void everyFailingFieldIsListed() throws Exception {
        assertNoAccountIsCreated(() -> send("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(INVALID))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'email')].message")
                        .value("Enter your email address."))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'password')].message")
                        .value("Enter your password.")));
    }

    @ParameterizedTest
    @MethodSource("malformedEmails")
    void aMalformedEmailIsRefused(String email) throws Exception {
        assertRefusedField(body(email, PASSWORD), "email", "Enter a valid email address.");
    }

    static List<String> malformedEmails() {
        return List.of(
                "ana.example.com", // no @
                "ana@work@example.com", // two @
                "@example.com", // empty local part
                "ana@example", // domain without a dot
                "an a@example.com", // inner whitespace
                "ana@exa\tmple.com",
                "ana b@example.com", // a no-break space is whitespace too
                "ana\u0000b@example.com", // a control character, which the database cannot store
                emailOfLength(255));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{not json", "[]", ""})
    void anUnreadableBodyIsRefusedWithTheSameMessage(String body) throws Exception {
        assertNoAccountIsCreated(() -> send(body)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(INVALID))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist()));
    }

    // --- Weak passwords ------------------------------------------------------------------------

    @Test
    void aPasswordOfElevenCharactersIsRefused() throws Exception {
        assertWeakPassword("qzvkwjxmpfy", "Use at least 12 characters.");
    }

    @Test
    void aPasswordOf129CharactersIsRefused() throws Exception {
        assertWeakPassword("q".repeat(129), "Use no more than 128 characters.");
    }

    @Test
    void aCommonPasswordIsRefused() throws Exception {
        assertWeakPassword("password1234", "This password is too common. Choose a different one.");
    }

    // --- One account per address -----------------------------------------------------------------

    @Test
    void theSameEmailInAnotherCaseIs409() throws Exception {
        String email = randomEmail();
        register(email, PASSWORD).andExpect(status().isCreated());

        MvcResult refused = register(email.toUpperCase(), "another-password-entirely")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value(ChatErrorCode.EMAIL_UNAVAILABLE.userMessage()))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist())
                .andReturn();

        assertThat(accountsFor(email)).isEqualTo(1);
        assertNotSignedIn(refused);
    }

    @Test
    void twoSignUpsAtOnceForOneEmailGiveOneAccount() throws Exception {
        String email = randomEmail();
        // Neither insert runs until both requests have reached it, so no earlier check can help.
        CyclicBarrier bothAtTheInsert = new CyclicBarrier(2);
        doAnswer(invocation -> {
            bothAtTheInsert.await(20, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(users).insert(any(), eq(email), any());
        Callable<Integer> signUp =
                () -> register(email, PASSWORD).andReturn().getResponse().getStatus();

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = pool.submit(signUp);
            Future<Integer> second = pool.submit(signUp);

            assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(accountsFor(email)).isEqualTo(1);
    }

    // --- Failures of other parts ------------------------------------------------------------------

    @Test
    void anAccountStoreFailureIs500AndCreatesNothing() throws Exception {
        String email = randomEmail();
        doThrow(new DataAccessResourceFailureException("database down"))
                .when(users).insert(any(), eq(email), any());

        MvcResult result = register(email, PASSWORD)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value(ChatErrorCode.INTERNAL_ERROR.userMessage()))
                .andReturn();

        verify(users).insert(any(), eq(email), any());
        assertThat(accountsFor(email)).isZero();
        assertNotSignedIn(result);
    }

    @Test
    void signUpDoesNotDependOnTheModelProvider() throws Exception {
        when(chatModel.stream(any(Prompt.class))).thenThrow(new IllegalStateException("provider down"));
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("provider down"));

        register(randomEmail(), PASSWORD).andExpect(status().isCreated());

        verify(chatModel, never()).stream(any(Prompt.class));
        verify(chatModel, never()).call(any(Prompt.class));
    }

    // --- Helpers -----------------------------------------------------------------------------------

    private ResultActions register(String email, String password) throws Exception {
        return send(body(email, password));
    }

    private ResultActions send(String body) throws Exception {
        return mvc.perform(post("/api/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** A request body with only the fields that are not null. */
    private String body(String email, String password) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (email != null) {
            fields.put("email", email);
        }
        if (password != null) {
            fields.put("password", password);
        }
        return objectMapper.writeValueAsString(fields);
    }

    /** Exactly one field is refused, with {@code INVALID_REQUEST}, and nothing is created. */
    private void assertRefusedField(String body, String field, String message) throws Exception {
        assertNoAccountIsCreated(() -> send(body)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(INVALID))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(message)));
    }

    private void assertWeakPassword(String password, String reason) throws Exception {
        assertNoAccountIsCreated(() -> register(randomEmail(), password)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WEAK_PASSWORD"))
                .andExpect(jsonPath("$.message").value(ChatErrorCode.WEAK_PASSWORD.userMessage()))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(reason)));
    }

    /** Test classes share one database but run one at a time, so the total is stable here. */
    private void assertNoAccountIsCreated(Callable<ResultActions> refusedCall) throws Exception {
        long before = accounts();
        MvcResult result = refusedCall.call().andReturn();
        assertThat(accounts()).isEqualTo(before);
        assertNotSignedIn(result);
    }

    private static void assertNotSignedIn(MvcResult result) {
        HttpSession session = result.getRequest().getSession(false);
        if (session != null) {
            assertThat(session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY))
                    .as("security context after a refused sign-up")
                    .isNull();
        }
    }

    private long accounts() {
        return jdbc.sql("select count(*) from users").query(Long.class).single();
    }

    private long accountsFor(String email) {
        return jdbc.sql("select count(*) from users where lower(email) = lower(:email)")
                .param("email", email)
                .query(Long.class)
                .single();
    }

    private static String randomEmail() {
        return "sign-up-" + UUID.randomUUID() + "@example.com";
    }

    /** A well-formed, unused address of exactly this many characters. */
    private static String emailOfLength(int length) {
        String domain = "@example.com";
        String local = UUID.randomUUID().toString();
        return local + "a".repeat(length - local.length() - domain.length()) + domain;
    }
}
