package ai.caramel.support.web;

import static org.assertj.core.api.Assertions.assertThat;

import ai.caramel.support.chat.ChatErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * The authentication error codes and the optional {@code fieldErrors} member of the error body
 * (feature 002, research A-13, contracts/auth-api.openapi.yaml).
 */
class ApiErrorTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', delimiter = '|', textBlock = """
            UNAUTHENTICATED        | 401 | false | Your session has expired. Please sign in again.
            INVALID_CREDENTIALS    | 401 | false | Email or password is incorrect
            EMAIL_UNAVAILABLE      | 409 | false | We couldn't create an account with this email. If you already have one, sign in, or contact support to reset your password.
            WEAK_PASSWORD          | 400 | false | Choose a different password.
            CSRF_INVALID           | 403 | true  | Something went wrong with your request. Please try again.
            CONVERSATION_NOT_FOUND | 404 | false | This conversation is no longer available. Please start a new chat.
            """)
    void eachNewCodeHasItsStatusMessageAndRetryRule(
            String name, int status, boolean retryable, String message) {
        ChatErrorCode code = ChatErrorCode.valueOf(name);

        assertThat(code.userMessage()).isEqualTo(message);
        assertThat(code.retryable()).isEqualTo(retryable);
        assertThat(GlobalExceptionHandler.statusFor(code)).isEqualTo(HttpStatus.valueOf(status));
    }

    @Test
    void anErrorWithoutFieldErrorsKeepsTheShapeItHadBefore() {
        JsonNode body = json(ApiError.of(ChatErrorCode.TIMEOUT));

        assertThat(body.has("fieldErrors")).isFalse();
        assertThat(body.has("retryAfterSeconds")).isTrue();
        assertThat(body.get("retryAfterSeconds").isNull()).isTrue();
        assertThat(body.get("code").asString()).isEqualTo("TIMEOUT");
    }

    @Test
    void fieldErrorsAreIncludedWhenThereAreAny() {
        ApiError error = new ApiError(
                ChatErrorCode.WEAK_PASSWORD,
                ChatErrorCode.WEAK_PASSWORD.userMessage(),
                null,
                List.of(new ApiError.FieldError("password", "x")));

        JsonNode fieldErrors = json(error).get("fieldErrors");

        assertThat(fieldErrors.size()).isEqualTo(1);
        assertThat(fieldErrors.get(0).get("field").asString()).isEqualTo("password");
        assertThat(fieldErrors.get(0).get("message").asString()).isEqualTo("x");
    }

    private JsonNode json(ApiError error) {
        return objectMapper.readTree(objectMapper.writeValueAsString(error));
    }
}
