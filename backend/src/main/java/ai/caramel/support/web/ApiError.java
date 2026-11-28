package ai.caramel.support.web;

import ai.caramel.support.chat.ChatErrorCode;
import ai.caramel.support.chat.ChatFailure;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * JSON error body for failures that happen before a stream starts (contracts/chat-api.openapi.yaml),
 * also used for the SSE {@code error} event. {@code retryAfterSeconds} is set only for
 * {@code RATE_LIMITED}. {@code fieldErrors} is used only by the sign-in and sign-up endpoints and is
 * left out of the JSON when empty, so chat error bodies keep their shape.
 */
public record ApiError(
        ChatErrorCode code,
        String message,
        Integer retryAfterSeconds,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldError> fieldErrors) {

    /** One refused input field and why, in user-safe text. */
    public record FieldError(String field, String message) {}

    public ApiError(ChatErrorCode code, String message, Integer retryAfterSeconds) {
        this(code, message, retryAfterSeconds, List.of());
    }

    public static ApiError of(ChatErrorCode code) {
        return new ApiError(code, code.userMessage(), null);
    }

    public static ApiError from(ChatFailure failure) {
        return new ApiError(failure.code(), failure.message(), failure.retryAfterSeconds());
    }
}
