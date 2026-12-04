package com.uasz.alumni.joboffer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.uasz.alumni.joboffer.jwt.ServiceTokenProvider;
import com.uasz.alumni.notificationmessaging.spi.model.UserUnreadCounts;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

/**
 * Client réel (proxy {@code @Retryable} compris) contre un faux notification-messaging-service HTTP :
 * chemin interne, jeton de service, un seul retry sur les erreurs transitoires (ALUM-243, ADR-0006).
 */
class UnreadCountsClientTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef0123456789abcdef".getBytes());
    private static final UUID USER_ID = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");

    private HttpServer server;
    /** Codes HTTP à renvoyer dans l'ordre (le dernier est répété). */
    private final ConcurrentLinkedQueue<Integer> replies = new ConcurrentLinkedQueue<>();
    private final List<Received> received = new CopyOnWriteArrayList<>();
    private volatile int last = 200;

    private record Received(String method, String path, String authorization) {
    }

    @Configuration
    @EnableResilientMethods
    static class ResilienceOnly {
    }

    @BeforeEach
    void startFakeService() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/internal/users/", exchange -> {
            received.add(new Received(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("Authorization")));
            Integer reply = replies.poll();
            int status = reply == null ? last : (last = reply);
            String body = status == 200
                    ? "{\"notifications\":3,\"messages\":5}"
                    : "{\"code\":\"X\",\"message\":\"x\"}";
            byte[] json = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, json.length);
            exchange.getResponseBody().write(json);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopFakeService() {
        server.stop(0);
    }

    private void respond(Integer... sequence) {
        replies.addAll(List.of(sequence));
    }

    private void withClient(Consumer<UnreadCountsClient> test) {
        new ApplicationContextRunner()
                .withInitializer(context -> context.getBeanFactory()
                        .setConversionService(ApplicationConversionService.getSharedInstance()))
                .withUserConfiguration(ResilienceOnly.class, UnreadCountsClient.class, ServiceTokenProvider.class)
                .withPropertyValues(
                        "jwt.secret=" + SECRET,
                        "jwt.issuer=alumni-uasz-user",
                        "spring.application.name=job-offer-service",
                        "service-token.issuer=alumni-uasz-internal",
                        "service-token.ttl=5m",
                        "notification.base-url=http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                        "notification.connect-timeout=1s",
                        "notification.read-timeout=1s",
                        "notification.unread.retry.max-retries=1",
                        "notification.unread.retry.delay-ms=10",
                        "notification.unread.retry.multiplier=2",
                        "notification.unread.retry.max-delay-ms=50")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    test.accept(context.getBean(UnreadCountsClient.class));
                });
    }

    @Test
    void litLesNonLusAvecUnJetonDeService() {
        respond(200);

        withClient(client -> {
            UserUnreadCounts counts = client.unreadCounts(USER_ID);
            assertThat(counts.getNotifications()).isEqualTo(3);
            assertThat(counts.getMessages()).isEqualTo(5);
        });

        assertThat(received).hasSize(1);
        Received call = received.getFirst();
        assertThat(call.method()).isEqualTo("GET");
        assertThat(call.path()).isEqualTo("/v1/internal/users/" + USER_ID + "/unread-counts");

        // jamais le JWT de l'utilisateur : un jeton de service destiné à notification-messaging-service
        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(SECRET)))
                .build()
                .parseSignedClaims(call.authorization().substring("Bearer ".length()))
                .getPayload();
        assertThat(claims.getAudience()).containsExactly("notification-messaging-service");
        assertThat(claims.get("role", String.class)).isEqualTo("SERVICE");
    }

    @Test
    void rejoueUneSeuleFoisUneErreurTransitoire() {
        respond(503, 200);

        withClient(client -> assertThat(client.unreadCounts(USER_ID).getMessages()).isEqualTo(5));

        assertThat(received).hasSize(2);
    }

    @Test
    void abandonneApresUnRetry() {
        respond(503);

        withClient(client -> assertThatThrownBy(() -> client.unreadCounts(USER_ID))
                .isInstanceOf(HttpServerErrorException.ServiceUnavailable.class));

        assertThat(received).hasSize(2); // 1 essai + 1 retry
    }

    @Test
    void neRejouePasUneErreurClient() {
        respond(403);

        withClient(client -> assertThatThrownBy(() -> client.unreadCounts(USER_ID))
                .isInstanceOf(HttpClientErrorException.Forbidden.class));

        assertThat(received).hasSize(1);
    }
}
