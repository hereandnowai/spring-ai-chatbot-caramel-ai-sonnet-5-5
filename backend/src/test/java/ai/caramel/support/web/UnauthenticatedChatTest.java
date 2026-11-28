package ai.caramel.support.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.caramel.support.TestcontainersConfiguration;
import ai.caramel.support.chat.ChatErrorCode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Constitution VI: every chat endpoint needs a session. A call without one is answered 401 with a
 * JSON body, never a redirect, and changes nothing. This holds with and without a CSRF token.
 *
 * <p>Each method gets a fresh context. Spring Security's {@code csrf()} test helper replaces the
 * filter's token repository with one that stores tokens in a session, for as long as the context
 * lives. In a shared context, the checks for "no session" and for the token cookie would then
 * depend on which test ran first.
 */
@SpringBootTest(properties = "spring.ai.google.genai.api-key=test-key-not-real")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class UnauthenticatedChatTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ChatMemory chatMemory;

    @MockitoBean
    private ChatModel chatModel;

    private final String conversation = UUID.randomUUID().toString();

    private final List<Message> seeded =
            List.of(new UserMessage("seeded question"), new AssistantMessage("seeded answer"));

    @BeforeEach
    void seedMemory() {
        chatMemory.add(conversation, seeded);
    }

    @Test
    void sendingAMessageWithACsrfTokenIs401() throws Exception {
        assertRefused(chatTurn().with(csrf()));
        assertNothingChanged();
    }

    @Test
    void sendingAMessageWithoutACsrfTokenIs401() throws Exception {
        assertRefused(chatTurn());
        assertNothingChanged();
    }

    @Test
    void clearingAConversationWithACsrfTokenIs401() throws Exception {
        assertRefused(delete("/api/chat/" + conversation).with(csrf()));
        assertNothingChanged();
    }

    @Test
    void clearingAConversationWithoutACsrfTokenIs401() throws Exception {
        assertRefused(delete("/api/chat/" + conversation));
        assertNothingChanged();
    }

    @Test
    void readingAConversationIs401() throws Exception {
        assertRefused(get("/api/chat/" + conversation));
        assertNothingChanged();
    }

    /** The first call the app makes: a visitor learns they are signed out and gets a CSRF token. */
    @Test
    void askingWhoIsSignedInIs401AndSetsTheCsrfCookie() throws Exception {
        MvcResult result = assertRefused(get("/api/auth/me"));

        cookie().exists("XSRF-TOKEN").match(result);
        // The page script copies the value into a header, so this cookie must be readable.
        cookie().httpOnly("XSRF-TOKEN", false).match(result);
    }

    private MockHttpServletRequestBuilder chatTurn() {
        return post("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM) // as the real client sends it
                .content("{\"conversationId\":\"" + conversation + "\",\"message\":\"hi\"}");
    }

    private MvcResult assertRefused(MockHttpServletRequestBuilder call) throws Exception {
        MvcResult result = mvc.perform(call)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value(ChatErrorCode.UNAUTHENTICATED.userMessage()))
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(header().doesNotExist("Location"))
                .andExpect(request().asyncNotStarted())
                .andReturn();
        assertThat(result.getRequest().getSession(false)).as("session created by a refused call").isNull();
        return result;
    }

    private void assertNothingChanged() {
        verify(chatModel, never()).stream(any(Prompt.class));
        assertThat(chatMemory.get(conversation)).containsExactlyElementsOf(seeded);
    }
}
