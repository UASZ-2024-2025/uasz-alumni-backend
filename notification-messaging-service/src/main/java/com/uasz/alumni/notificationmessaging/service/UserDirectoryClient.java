package com.uasz.alumni.notificationmessaging.service;

import com.uasz.alumni.notificationmessaging.jwt.ServiceTokenProvider;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Existence d'un compte, lue dans user-service ({@code GET /internal/users/{id}}, jeton de service, ADR-0010).
 * Sert à refuser un message adressé à un compte inexistant (ALUM-271). Seul un 404 dit « inexistant » :
 * si user-service ne répond pas, on laisse passer (fail-open) plutôt que de bloquer la messagerie.
 */
@Component
public class UserDirectoryClient {

    static final String TARGET_SERVICE = "user-service";
    private static final Logger log = LoggerFactory.getLogger(UserDirectoryClient.class);

    private final RestClient http;
    private final ServiceTokenProvider tokens;

    public UserDirectoryClient(@Value("${user-service.base-url:http://localhost:8081/v1}") String baseUrl,
                               @Value("${user-service.connect-timeout:2s}") Duration connectTimeout,
                               @Value("${user-service.read-timeout:3s}") Duration readTimeout,
                               ServiceTokenProvider tokens) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.tokens = tokens;
    }

    /** Faux seulement si user-service répond 404 ; vrai s'il trouve le compte ou s'il ne répond pas. */
    public boolean exists(UUID userId) {
        try {
            http.get()
                .uri("/internal/users/{id}", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.tokenFor(TARGET_SERVICE))
                .retrieve()
                .toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        } catch (RuntimeException e) {
            log.warn("Destinataire {} non vérifié (user-service indisponible) : {}", userId, e.toString());
            return true;
        }
    }
}
