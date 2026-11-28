package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The password rules (feature 002, data-model.md): Unicode NFKC first, then 12 to 128 code points,
 * no composition rules, and not on the bundled common-password list.
 */
class PasswordPolicyTest {

    private static final String TOO_SHORT = "Use at least 12 characters.";
    private static final String TOO_LONG = "Use no more than 128 characters.";
    private static final String TOO_COMMON = "This password is too common. Choose a different one.";

    /** Outside the basic multilingual plane: one code point, two Java chars. */
    private static final String EMOJI = "😀";

    private static final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void elevenCharactersAreTooShort() {
        assertThat(policy.violation("qzvkwjxmpfy")).contains(TOO_SHORT);
    }

    @Test
    void twelveCharactersPass() {
        assertThat(policy.violation("qzvkwjxmpfyg")).isEmpty();
    }

    @Test
    void oneHundredAndTwentyEightCharactersPass() {
        assertThat(policy.violation("q".repeat(128))).isEmpty();
    }

    @Test
    void oneHundredAndTwentyNineCharactersAreTooLong() {
        assertThat(policy.violation("q".repeat(129))).contains(TOO_LONG);
    }

    @Test
    void lengthIsCountedInCodePoints() {
        // 22 Java chars, but 11 characters to the person typing them.
        assertThat(policy.violation(EMOJI.repeat(11))).contains(TOO_SHORT);
        assertThat(policy.violation(EMOJI.repeat(12))).isEmpty();
        // 256 Java chars, 128 characters.
        assertThat(policy.violation(EMOJI.repeat(128))).isEmpty();
    }

    @Test
    void lengthIsCountedAfterNormalization() {
        // "e" followed by a combining accent is two code points before NFKC and one after.
        String decomposed = "é";

        assertThat(policy.violation(decomposed.repeat(11))).contains(TOO_SHORT);
        assertThat(policy.violation(decomposed.repeat(128))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "mwqzkvtrbhxy", // lower case letters only
        "731946285013", // digits only
        "     qzv    ", // spaces count
        "correct horse battery staple"
    })
    void thereAreNoCompositionRules(String password) {
        assertThat(policy.violation(password)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "password1234",
        "Password1234",
        "PASSWORD1234",
        "123456789012",
        // Full-width letters and digits, which NFKC turns into "password1234".
        "ｐａｓｓｗｏｒｄ１２３４"
    })
    void aCommonPasswordIsRefusedIgnoringCase(String password) {
        assertThat(policy.violation(password)).contains(TOO_COMMON);
    }

    /** The list's own comment lines (its source and licence) are not entries. */
    @Test
    void commentLinesInTheListAreNotPasswords() {
        assertThat(policy.violation("# Copyright (c) 2018 Daniel Miessler")).isEmpty();
    }

    @Test
    void normalizingAppliesNfkc() {
        assertThat(policy.normalize("é")).isEqualTo("é");
        assertThat(policy.normalize("Ａｂ１")).isEqualTo("Ab1");
    }

    /** Normalizing keeps the case and the spaces: they are part of the password. */
    @Test
    void normalizingChangesNothingElse() {
        assertThat(policy.normalize("  Mixed Case 42  ")).isEqualTo("  Mixed Case 42  ");
    }
}
