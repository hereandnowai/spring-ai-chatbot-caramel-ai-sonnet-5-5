package ai.caramel.support.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/** How an account row becomes the signed-in user. The repository is a mock. */
class UserLookupTest {

    private static final UUID ID = UUID.randomUUID();
    private static final String EMAIL = "ana@example.com";
    private static final String HASH = "{test}stored-hash-value";

    private final UserRepository repository = mock(UserRepository.class);
    private final UserDetailsService lookup = new SecurityConfig().userDetailsService(repository);

    @Test
    void aKnownEmailGivesAnAuthenticatedUser() {
        when(repository.findByEmail(EMAIL))
                .thenReturn(Optional.of(new UserRepository.StoredUser(ID, EMAIL, HASH)));

        UserDetails found = lookup.loadUserByUsername(EMAIL);

        assertThat(found).isInstanceOfSatisfying(AuthenticatedUser.class, user -> {
            assertThat(user.id()).isEqualTo(ID);
            assertThat(user.email()).isEqualTo(EMAIL);
            assertThat(user.getPassword()).isEqualTo(HASH);
        });
    }

    /** The hash is erased after each sign-in, so one instance must never be handed out twice. */
    @Test
    void everyCallGivesANewInstance() {
        when(repository.findByEmail(EMAIL))
                .thenReturn(Optional.of(new UserRepository.StoredUser(ID, EMAIL, HASH)));

        UserDetails first = lookup.loadUserByUsername(EMAIL);
        ((CredentialsContainer) first).eraseCredentials();
        UserDetails second = lookup.loadUserByUsername(EMAIL);

        assertThat(second).isNotSameAs(first);
        assertThat(second.getPassword()).isEqualTo(HASH);
    }

    @Test
    void anUnknownEmailIsRefused() {
        when(repository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> lookup.loadUserByUsername(EMAIL))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessageNotContaining(EMAIL);
    }
}
