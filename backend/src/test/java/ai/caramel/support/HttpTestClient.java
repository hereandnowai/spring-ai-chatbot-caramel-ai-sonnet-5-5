package ai.caramel.support;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import tools.jackson.databind.json.JsonMapper;

/**
 * A browser-like client for tests over a real port (feature 002, research A-19). It keeps the
 * cookies it is given and copies the CSRF cookie into the {@code X-XSRF-TOKEN} header, as the app
 * does.
 *
 * <p>Cookies are handled by hand, not by a {@link java.net.CookieHandler}, which would hold back a
 * {@code Secure} cookie over plain HTTP. Cookie values are credentials: do not print them.
 */
public final class HttpTestClient {

    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(TIMEOUT)
            .build();
    private final String baseUrl;
    private final Map<String, String> cookies = new LinkedHashMap<>();

    public HttpTestClient(int port) {
        this.baseUrl = "http://localhost:" + port;
    }

    public HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return send(request(path).GET(), HttpResponse.BodyHandlers.ofString());
    }

    public HttpResponse<String> post(String path, String json) throws IOException, InterruptedException {
        return send(withCsrf(jsonPost(path, json)), HttpResponse.BodyHandlers.ofString());
    }

    /** A {@code POST} whose reply is read as it arrives, as for the chat's event stream. */
    public HttpResponse<InputStream> postStream(String path, String json)
            throws IOException, InterruptedException {
        HttpRequest.Builder call = jsonPost(path, json).setHeader("Accept", "text/event-stream");
        return send(withCsrf(call), HttpResponse.BodyHandlers.ofInputStream());
    }

    /** A {@code POST} with the cookies but no CSRF header, as a forged request would be. */
    public HttpResponse<String> postWithoutCsrf(String path, String json)
            throws IOException, InterruptedException {
        return send(jsonPost(path, json), HttpResponse.BodyHandlers.ofString());
    }

    public HttpResponse<String> delete(String path) throws IOException, InterruptedException {
        return send(withCsrf(request(path).DELETE()), HttpResponse.BodyHandlers.ofString());
    }

    /** Signs up through the API. On success this client is signed in. */
    public HttpResponse<String> register(String email, String password)
            throws IOException, InterruptedException {
        return post("/api/auth/register",
                JSON.writeValueAsString(Map.of("email", email, "password", password)));
    }

    /** The cookies this client holds, by name. Changing the map changes what is sent next. */
    public Map<String, String> cookies() {
        return cookies;
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(TIMEOUT);
    }

    private HttpRequest.Builder jsonPost(String path, String json) {
        return request(path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
    }

    /** Adds the CSRF header, first asking the server for a token if this client has none. */
    private HttpRequest.Builder withCsrf(HttpRequest.Builder call)
            throws IOException, InterruptedException {
        if (!cookies.containsKey(CSRF_COOKIE)) {
            get("/api/auth/me");
        }
        String token = cookies.get(CSRF_COOKIE);
        if (token == null) {
            throw new AssertionError("The server set no " + CSRF_COOKIE + " cookie");
        }
        return call.header(CSRF_HEADER, token);
    }

    private <T> HttpResponse<T> send(HttpRequest.Builder call, HttpResponse.BodyHandler<T> body)
            throws IOException, InterruptedException {
        if (!cookies.isEmpty()) {
            call.header("Cookie", cookies.entrySet().stream()
                    .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                    .collect(Collectors.joining("; ")));
        }
        HttpResponse<T> response = client.send(call.build(), body);
        // In order: sign-in deletes the CSRF cookie and then sets a new one.
        response.headers().allValues("Set-Cookie").forEach(this::remember);
        return response;
    }

    /** Applies one {@code Set-Cookie} header: an empty value or {@code Max-Age=0} deletes. */
    private void remember(String setCookie) {
        String[] parts = setCookie.split(";");
        int equals = parts[0].indexOf('=');
        if (equals < 1) {
            return;
        }
        String name = parts[0].substring(0, equals).trim();
        String value = parts[0].substring(equals + 1).trim();
        boolean expired = false;
        for (int i = 1; i < parts.length; i++) {
            expired |= parts[i].trim().equalsIgnoreCase("Max-Age=0");
        }
        if (value.isEmpty() || expired) {
            cookies.remove(name);
        } else {
            cookies.put(name, value);
        }
    }
}
