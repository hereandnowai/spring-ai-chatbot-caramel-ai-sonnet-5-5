package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.Serializable;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.userdetails.UserDetails;

/** The signed-in user that the session holds (feature 002, data-model.md, Authenticated user). */
class AuthenticatedUserTest {

    private static final UUID ID = UUID.randomUUID();
    private static final String EMAIL = "ana@example.com";
    private static final String HASH = "{test}stored-hash-value";

    private final AuthenticatedUser user = new AuthenticatedUser(ID, EMAIL, HASH);

    @Test
    void isASpringSecurityPrincipalThatCanEraseItsCredentials() {
        assertThat((Object) user).isInstanceOf(UserDetails.class).isInstanceOf(CredentialsContainer.class);
    }

    @Test
    void exposesTheIdAndUsesTheEmailAsUsername() {
        assertThat(user.id()).isEqualTo(ID);
        assertThat(user.email()).isEqualTo(EMAIL);
        assertThat(user.getUsername()).isEqualTo(EMAIL);
        assertThat(user.getPassword()).isEqualTo(HASH);
    }

    @Test
    void hasNoAuthorities() {
        assertThat(user.getAuthorities()).isEmpty();
    }

    @Test
    void forgetsTheHashWhenCredentialsAreErased() {
        user.eraseCredentials();

        assertThat(user.getPassword()).isNull();
    }

    @Test
    void printsNeitherTheHashNorTheEmail() {
        assertThat(user.toString()).contains(ID.toString()).doesNotContain(HASH).doesNotContain(EMAIL);
    }

    @Test
    void canBeSerializedWithTheSession() {
        assertThat((Object) user).isInstanceOf(Serializable.class);
    }

    @Test
    void isTheSameUserWhenTheIdIsTheSame() {
        AuthenticatedUser sameAccount = new AuthenticatedUser(ID, "other@example.com", null);
        AuthenticatedUser otherAccount = new AuthenticatedUser(UUID.randomUUID(), EMAIL, HASH);

        assertThat(user).isEqualTo(sameAccount).hasSameHashCodeAs(sameAccount).isNotEqualTo(otherAccount);
    }
}
