package ai.caramel.support.auth;

import ai.caramel.support.chat.ChatErrorCode;
import ai.caramel.support.web.ApiError;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tools.jackson.databind.ObjectMapper;

/**
 * Security configuration (feature 002). This class has no constructor on purpose: each bean takes
 * what it needs as a method parameter, so a test can import it or call one method on its own.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

    private static final String PASSWORD_ENCODING_ID = "argon2@SpringSecurity_v5_8";

    /** The only two calls open to a visitor, both as {@code POST}. */
    private static final String REGISTER_PATH = "/api/auth/register";
    private static final String LOGIN_PATH = "/api/auth/login";

    /**
     * Every request needs a signed-in user, except sign-up and sign-in. Refusals are JSON bodies:
     * there is no login page, no redirect, and no {@code WWW-Authenticate} challenge (research A-6).
     */
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            CookieCsrfTokenRepository csrfTokenRepository,
            SecurityContextRepository securityContextRepository,
            ObjectMapper objectMapper) {
        return http
                // spa() first: it sets its own repository, which the next call replaces.
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .headers(headers -> headers.addObjectPostProcessor(writeHeadersFirst()))
                .authorizeHttpRequests(requests -> requests
                        // A streamed reply finishes through an asynchronous dispatch of a request
                        // that was already authorized. Checking it again would cut the reply off
                        // when the session ends during the stream (research A-14).
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, REGISTER_PATH, LOGIN_PATH).permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                // A refused anonymous request must not create a session.
                .requestCache(cache -> cache.disable())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(unauthenticated(objectMapper))
                        .accessDeniedHandler(accessDenied(objectMapper)))
                .build();
    }

    /**
     * Argon2id, which has no 72-byte input limit (research A-3). The delegating encoder stores the
     * algorithm id with each hash, so a later change of algorithm needs no migration. It is built
     * by hand because Spring's factory method would hash new passwords with bcrypt.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder(
                PASSWORD_ENCODING_ID,
                Map.of(PASSWORD_ENCODING_ID, Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()));
    }

    /**
     * Looks accounts up by email. Every call returns a new object, because its password hash is
     * erased after sign-in. Defining this bean also stops Boot from creating a default user and
     * printing a generated password to the log (research A-15).
     */
    @Bean
    UserDetailsService userDetailsService(UserRepository users) {
        return email -> users.findByEmail(email)
                .map(user -> new AuthenticatedUser(user.id(), user.email(), user.passwordHash()))
                .orElseThrow(() -> new UsernameNotFoundException("No account for this email"));
    }

    /**
     * Checks an email and password. The provider answers an unknown email and a wrong password with
     * the same exception, and hashes in both cases, so the two cannot be told apart.
     */
    @Bean
    AuthenticationManager authenticationManager(
            UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /**
     * The CSRF token lives in the {@code XSRF-TOKEN} cookie, which the page script can read and
     * copy into the {@code X-XSRF-TOKEN} header (research A-5). It is not the session credential.
     */
    @Bean
    CookieCsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    /** Keeps the signed-in user in the server-side session. */
    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /**
     * What happens at sign-in: the session gets a new id, so an id planted beforehand is useless,
     * and the CSRF token is replaced.
     */
    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(CookieCsrfTokenRepository csrfTokenRepository) {
        // A null attribute name makes the new token load at once. With the default handler, the
        // sign-in response would delete the cookie and set no new one.
        XorCsrfTokenRequestAttributeHandler loadNewToken = new XorCsrfTokenRequestAttributeHandler();
        loadNewToken.setCsrfRequestAttributeName(null);
        CsrfAuthenticationStrategy replaceCsrfToken = new CsrfAuthenticationStrategy(csrfTokenRepository);
        replaceCsrfToken.setRequestHandler(loadNewToken);
        return new CompositeSessionAuthenticationStrategy(
                List.of(new ChangeSessionIdAuthenticationStrategy(), replaceCsrfToken));
    }

    /**
     * Puts the security response headers on the response before the request goes any further. By
     * default they are added on the way out of the chain. For a streamed reply, another thread is
     * writing the same response by then, and the two can corrupt its headers and fail the reply.
     */
    private static ObjectPostProcessor<HeaderWriterFilter> writeHeadersFirst() {
        return new ObjectPostProcessor<>() {
            @Override
            public <O extends HeaderWriterFilter> O postProcess(O filter) {
                filter.setShouldWriteHeadersEagerly(true);
                return filter;
            }
        };
    }

    /** A protected call from a caller who is not signed in: 401. */
    private static AuthenticationEntryPoint unauthenticated(ObjectMapper objectMapper) {
        return (request, response, failure) ->
                write(response, HttpStatus.UNAUTHORIZED, ChatErrorCode.UNAUTHENTICATED, objectMapper);
    }

    /**
     * In practice a missing or wrong CSRF token. That check runs before authorization, so a caller
     * who is not signed in is answered 401 here too, as the contract requires. Sign-up and sign-in
     * are the exception: a visitor calls them, so a bad token there is 403.
     */
    private static AccessDeniedHandler accessDenied(ObjectMapper objectMapper) {
        RequestMatcher signUpOrSignIn = new OrRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, REGISTER_PATH),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, LOGIN_PATH));
        return (request, response, denial) -> {
            if (!isSignedIn() && !signUpOrSignIn.matches(request)) {
                write(response, HttpStatus.UNAUTHORIZED, ChatErrorCode.UNAUTHENTICATED, objectMapper);
            } else {
                write(response, HttpStatus.FORBIDDEN, ChatErrorCode.CSRF_INVALID, objectMapper);
            }
        };
    }

    private static boolean isSignedIn() {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        return caller != null
                && caller.isAuthenticated()
                && !(caller instanceof AnonymousAuthenticationToken);
    }

    private static void write(
            HttpServletResponse response, HttpStatus status, ChatErrorCode code, ObjectMapper objectMapper)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(ApiError.of(code)));
    }
}
