package ai.caramel.support.auth;

import ai.caramel.support.chat.ChatErrorCode;
import java.io.Serial;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Accounts (feature 002): normalizes and checks what a visitor typed, and stores a new account with
 * a hash of the password. It never logs an address or a password at sign-up.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** The longest address the {@code users.email} column holds. */
    private static final int MAX_EMAIL_LENGTH = 254;

    private static final String CHECK_INPUT = "Check your email and password and try again.";

    private final UserRepository users;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository users, PasswordPolicy passwordPolicy, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Creates an account. The returned user carries no password hash.
     *
     * @throws Rejection {@code INVALID_REQUEST} for a missing field or a malformed address,
     *     {@code WEAK_PASSWORD} for a password the policy refuses, or {@code EMAIL_UNAVAILABLE} when
     *     the address already has an account. Nothing is stored in any of these cases.
     */
    public AuthenticatedUser register(String email, String password) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        String address = email == null ? "" : normalizeEmail(email);
        if (address.isEmpty()) {
            fieldErrors.put("email", "Enter your email address.");
        } else if (!isValidEmail(address)) {
            fieldErrors.put("email", "Enter a valid email address.");
        }
        if (password == null || password.isEmpty()) {
            fieldErrors.put("password", "Enter your password.");
        }
        if (!fieldErrors.isEmpty()) {
            throw new Rejection(ChatErrorCode.INVALID_REQUEST, CHECK_INPUT, null, fieldErrors);
        }
        passwordPolicy.violation(password).ifPresent(reason -> {
            throw new Rejection(ChatErrorCode.WEAK_PASSWORD, Map.of("password", reason));
        });

        UUID id = UUID.randomUUID();
        // The hash is of the normalized password, so sign-in has to normalize the same way.
        String hash = passwordEncoder.encode(passwordPolicy.normalize(password));
        try {
            users.insert(id, address, hash);
        } catch (DuplicateKeyException e) {
            // The unique index decides, so two sign-ups at the same moment cannot both succeed.
            // The database message quotes the address, so the exception is not passed on.
            throw new Rejection(ChatErrorCode.EMAIL_UNAVAILABLE, Map.of());
        }
        log.info("sign-up userId={}", id);
        return new AuthenticatedUser(id, address, null);
    }

    /** The form in which an address is stored and looked up. */
    private static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * One {@code @}, a local part, a domain containing a dot, no whitespace, and short enough to
     * store. Whether the address exists is not checked: there is no email verification.
     */
    private static boolean isValidEmail(String address) {
        int at = address.indexOf('@');
        return address.codePointCount(0, address.length()) <= MAX_EMAIL_LENGTH
                && at > 0
                && at == address.lastIndexOf('@')
                && address.indexOf('.', at + 1) >= 0
                // isSpaceChar adds the no-break spaces. A control character cannot be stored.
                && address.codePoints().noneMatch(c -> Character.isWhitespace(c)
                        || Character.isSpaceChar(c)
                        || Character.isISOControl(c));
    }

    /**
     * A refusal to be shown to the visitor. It carries fixed, user-safe text and never the values
     * that were typed.
     */
    static final class Rejection extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 1L;

        private final ChatErrorCode code;
        private final String userMessage;
        private final Integer retryAfterSeconds;
        // Not serialized: a refusal is answered at once and never leaves the process.
        private final transient Map<String, String> fieldErrors;

        /** A refusal with the code's own message. */
        Rejection(ChatErrorCode code, Map<String, String> fieldErrors) {
            this(code, code.userMessage(), null, fieldErrors);
        }

        Rejection(ChatErrorCode code, String userMessage, Integer retryAfterSeconds,
                Map<String, String> fieldErrors) {
            super(code.name());
            this.code = code;
            this.userMessage = userMessage;
            this.retryAfterSeconds = retryAfterSeconds;
            // A copy that keeps the order the fields were checked in.
            this.fieldErrors = Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
        }

        ChatErrorCode code() {
            return code;
        }

        String userMessage() {
            return userMessage;
        }

        /** Seconds to wait before trying again, or null when waiting does not help. */
        Integer retryAfterSeconds() {
            return retryAfterSeconds;
        }

        /** Field name to the reason it was refused. Empty when no single field is at fault. */
        Map<String, String> fieldErrors() {
            return fieldErrors;
        }
    }
}
