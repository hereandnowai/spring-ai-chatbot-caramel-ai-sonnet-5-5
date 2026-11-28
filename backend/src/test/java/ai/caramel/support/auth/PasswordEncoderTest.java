package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

/** The password hashing algorithm (feature 002, research A-3). No application context is needed. */
class PasswordEncoderTest {

    /** The longest password the policy allows. */
    private static final String LONGEST = "a1-".repeat(42) + "xy";

    private final PasswordEncoder encoder = new SecurityConfig().passwordEncoder();

    @Test
    void hashesWithArgon2idAndRecordsTheAlgorithm() {
        assertThat(encoder.encode(LONGEST)).startsWith("{argon2@SpringSecurity_v5_8}$argon2id$");
    }

    @Test
    void aPasswordOf128CharactersMatchesItsHash() {
        assertThat(LONGEST).hasSize(128);

        assertThat(encoder.matches(LONGEST, encoder.encode(LONGEST))).isTrue();
    }

    @Test
    void everyCharacterCountsIncludingTheLast() {
        String differentLast = LONGEST.substring(0, LONGEST.length() - 1) + "z";

        assertThat(encoder.matches(differentLast, encoder.encode(LONGEST))).isFalse();
    }

    @Test
    void encodingTheSamePasswordTwiceGivesDifferentValues() {
        assertThat(encoder.encode(LONGEST)).isNotEqualTo(encoder.encode(LONGEST));
    }

    /** Printed for quickstart step 14: one hash should take about 250 ms or less. */
    @Test
    void reportsHowLongOneEncodeTakes() {
        long start = System.nanoTime();
        String encoded = encoder.encode(LONGEST);
        long millis = (System.nanoTime() - start) / 1_000_000L;

        System.out.println("One Argon2id encode took " + millis + " ms");
        assertThat(encoded).isNotBlank();
    }
}
