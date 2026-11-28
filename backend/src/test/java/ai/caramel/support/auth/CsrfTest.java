package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.caramel.support.AuthTestSupport;
import ai.caramel.support.TestcontainersConfiguration;
import ai.caramel.support.chat.ChatErrorCode;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Constitution VI: a state-changing request needs a valid CSRF token. A signed-in caller without
 * one gets 403, and so does a sign-up or sign-in attempt. (An anonymous chat call gets 401 instead,
 * which {@code UnauthenticatedChatTest} covers.)
 */
@SpringBootTest(properties = "spring.ai.google.genai.api-key=test-key-not-real")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CsrfTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void aSignedInMessageWithoutATokenIs403() throws Exception {
        assertForged(chatTurn().with(user(AuthTestSupport.randomUser())));

        verify(chatModel, never()).stream(any(Prompt.class));
    }

    @Test
    void aSignedInClearWithoutATokenIs403() throws Exception {
        assertForged(clearRandomConversation().with(user(AuthTestSupport.randomUser())));
    }

    @Test
    void aSignedInMessageWithAWrongTokenIs403() throws Exception {
        assertForged(withWrongToken(chatTurn()).with(user(AuthTestSupport.randomUser())));

        verify(chatModel, never()).stream(any(Prompt.class));
    }

    @Test
    void aSignedInClearWithAWrongTokenIs403() throws Exception {
        assertForged(withWrongToken(clearRandomConversation()).with(user(AuthTestSupport.randomUser())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/register", "/api/auth/login"})
    void anAnonymousSignUpOrSignInWithoutATokenIs403(String path) throws Exception {
        // The token is checked before the body is read, so the body needs no credentials.
        assertForged(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"));
    }

    @Test
    void aSignedInRequestWithATokenIsLetThrough() throws Exception {
        int status = mvc.perform(clearRandomConversation()
                        .with(AuthTestSupport.signedIn(AuthTestSupport.randomUser())))
                .andReturn()
                .getResponse()
                .getStatus();

        assertThat(status).isNotIn(401, 403);
    }

    private void assertForged(MockHttpServletRequestBuilder call) throws Exception {
        mvc.perform(call)
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"))
                .andExpect(jsonPath("$.message").value(ChatErrorCode.CSRF_INVALID.userMessage()))
                .andExpect(header().doesNotExist("Location"))
                .andExpect(request().asyncNotStarted());
    }

    private static MockHttpServletRequestBuilder chatTurn() {
        return post("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM) // as the real client sends it
                .content("{\"conversationId\":\"" + UUID.randomUUID() + "\",\"message\":\"hi\"}");
    }

    private static MockHttpServletRequestBuilder clearRandomConversation() {
        return delete("/api/chat/" + UUID.randomUUID());
    }

    /** A token cookie and a header that do not match. */
    private static MockHttpServletRequestBuilder withWrongToken(MockHttpServletRequestBuilder call) {
        return call.cookie(new Cookie("XSRF-TOKEN", UUID.randomUUID().toString()))
                .header("X-XSRF-TOKEN", UUID.randomUUID().toString());
    }
}
