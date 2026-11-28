package ai.caramel.support.auth;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The password rules (feature 002, research A-4): 12 to 128 characters, no composition rules, and
 * not a common password. The common-password list is bundled with the application, so checking it
 * needs no other service and sends nothing anywhere.
 */
@Component
public class PasswordPolicy {

    private static final int MIN_LENGTH = 12;
    private static final int MAX_LENGTH = 128;
    private static final String COMMON_PASSWORDS = "auth/common-passwords.txt";

    private final Set<String> commonPasswords = load(COMMON_PASSWORDS);

    /**
     * Unicode NFKC, so the same text typed on different systems is the same password. Apply it
     * before hashing and before checking a password, at sign-up and at sign-in.
     */
    public String normalize(String password) {
        return Normalizer.normalize(password, Normalizer.Form.NFKC);
    }

    /** Why this password is refused, in user-safe text, or empty when it is acceptable. */
    public Optional<String> violation(String password) {
        String normalized = normalize(password);
        // Code points, so a character outside the basic plane counts once.
        int length = normalized.codePointCount(0, normalized.length());
        if (length < MIN_LENGTH) {
            return Optional.of("Use at least " + MIN_LENGTH + " characters.");
        }
        if (length > MAX_LENGTH) {
            return Optional.of("Use no more than " + MAX_LENGTH + " characters.");
        }
        if (commonPasswords.contains(comparable(normalized))) {
            return Optional.of("This password is too common. Choose a different one.");
        }
        return Optional.empty();
    }

    /** The form in which a password and a list entry are compared: letter case is ignored. */
    private static String comparable(String normalized) {
        return normalized.toLowerCase(Locale.ROOT);
    }

    /** Reads the list once. Blank lines and lines starting with {@code #} are not entries. */
    private Set<String> load(String path) {
        try (BufferedReader lines = new BufferedReader(
                new InputStreamReader(new ClassPathResource(path).getInputStream(), UTF_8))) {
            return lines.lines()
                    .filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .map(line -> comparable(normalize(line)))
                    .collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            // Without the list, common passwords would be accepted. Stop startup instead.
            throw new UncheckedIOException("Cannot read the common-password list " + path, e);
        }
    }
}
