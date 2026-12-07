package com.uasz.alumni.notificationmessaging.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import com.uasz.alumni.notificationmessaging.jwt.ServiceTokenProvider;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Client réel contre un faux user-service : seul un 404 dit « compte inexistant » (ALUM-271). */
class UserDirectoryClientTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef0123456789abcdef".getBytes());
    private static final UUID USER = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");

    private final ServiceTokenProvider tokens = new ServiceTokenProvider(
            SECRET, "alumni-uasz", "alumni-uasz-internal", "notification-messaging-service", Duration.ofMinutes(5));
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private volatile int status = 200;
    private HttpServer server;

    @BeforeEach
    void startFakeUserService() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/internal/users", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            path.set(exchange.getRequestURI().getPath());
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private UserDirectoryClient client(String baseUrl) {
        return new UserDirectoryClient(baseUrl, Duration.ofSeconds(1), Duration.ofSeconds(1), tokens);
    }

    private UserDirectoryClient client() {
        return client("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
    }

    @Test
    void anExistingAccount_isFound_withAServiceToken() {
        assertThat(client().exists(USER)).isTrue();
        assertThat(path.get()).isEqualTo("/v1/internal/users/" + USER);
        assertThat(authorization.get()).startsWith("Bearer ey");
    }

    @Test
    void a404_meansTheAccountDoesNotExist() {
        status = 404;

        assertThat(client().exists(USER)).isFalse();
    }

    @Test
    void aServerError_letsTheMessageThrough() {
        status = 503;

        assertThat(client().exists(USER)).isTrue();
    }

    @Test
    void anUnreachableUserService_letsTheMessageThrough() {
        server.stop(0);

        assertThat(client("http://127.0.0.1:1/v1").exists(USER)).isTrue();
    }
}
