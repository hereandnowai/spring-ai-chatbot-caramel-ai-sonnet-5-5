package ai.caramel.support.auth;

import ai.caramel.support.chat.ChatErrorCode;
import ai.caramel.support.web.ApiError;
import ai.caramel.support.web.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-up over JSON (contracts/auth-api.openapi.yaml). A successful call signs the browser in: the
 * session cookie is the only credential it receives.
 *
 * <p>The exception handlers here apply to these endpoints only, so that a bad auth body is not
 * answered with the chat's message about message length.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** Session attribute holding the {@link java.time.Instant} of sign-in, for the age limit. */
    public static final String SIGNED_IN_AT = "signedInAt";

    private static final String UNREADABLE_BODY = "Check your email and password and try again.";

    private final AuthService authService;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final SecurityContextRepository contextRepository;
    private final Clock clock;

    public AuthController(
            AuthService authService,
            SessionAuthenticationStrategy sessionStrategy,
            SecurityContextRepository contextRepository,
            Clock clock) {
        this.authService = authService;
        this.sessionStrategy = sessionStrategy;
        this.contextRepository = contextRepository;
        this.clock = clock;
    }

    @PostMapping("/register")
    public ResponseEntity<Me> register(
            @RequestBody Credentials credentials,
            HttpServletRequest request,
            HttpServletResponse response) {
        AuthenticatedUser user = authService.register(credentials.email(), credentials.password());
        establishSession(user, request, response);
        return ResponseEntity.status(HttpStatus.CREATED).body(Me.of(user));
    }

    /**
     * Signs this browser in as the user. A custom sign-in endpoint has to do each of these steps
     * itself, in this order (research A-6).
     */
    private void establishSession(
            AuthenticatedUser user, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication =
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        // A new session id and a new CSRF token, before the session holds anything of value.
        sessionStrategy.onAuthentication(authentication, request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        request.getSession().setAttribute(SIGNED_IN_AT, clock.instant());
    }

    @ExceptionHandler(AuthService.Rejection.class)
    ResponseEntity<ApiError> refused(AuthService.Rejection rejection) {
        List<ApiError.FieldError> fieldErrors = rejection.fieldErrors().entrySet().stream()
                .map(field -> new ApiError.FieldError(field.getKey(), field.getValue()))
                .toList();
        return error(
                GlobalExceptionHandler.statusFor(rejection.code()),
                new ApiError(rejection.code(), rejection.userMessage(),
                        rejection.retryAfterSeconds(), fieldErrors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadableBody() {
        return error(
                HttpStatus.BAD_REQUEST,
                new ApiError(ChatErrorCode.INVALID_REQUEST, UNREADABLE_BODY, null));
    }

    private static ResponseEntity<ApiError> error(HttpStatus status, ApiError body) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    /** The request body. Its text form hides both values, so it cannot reach a log by accident. */
    record Credentials(String email, String password) {

        @Override
        public String toString() {
            return "Credentials[hidden]";
        }
    }

    /** The signed-in user, as the browser sees it. */
    public record Me(String id, String email) {

        static Me of(AuthenticatedUser user) {
            return new Me(user.id().toString(), user.email());
        }
    }
}
