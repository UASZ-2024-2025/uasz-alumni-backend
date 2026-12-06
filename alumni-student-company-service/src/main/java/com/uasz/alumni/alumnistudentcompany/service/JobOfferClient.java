package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.jwt.ServiceTokenProvider;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Client de job-offer-service : {@code PUT /internal/companies/{id}/offers} (ALUM-271), pour reporter le nouveau
 * nom d'une entreprise sur ses offres. Jeton de service (ADR-0010), timeouts, retry sur les erreurs transitoires ;
 * l'opération est idempotente.
 */
@Component
public class JobOfferClient {

    static final String TARGET_SERVICE = "job-offer-service";
    static final String RENAME_PATH = "/internal/companies/{companyId}/offers";

    private final RestClient http;
    private final ServiceTokenProvider tokens;

    public JobOfferClient(@Value("${job-offer-service.base-url}") String baseUrl,
                          @Value("${job-offer-service.connect-timeout}") Duration connectTimeout,
                          @Value("${job-offer-service.read-timeout}") Duration readTimeout,
                          ServiceTokenProvider tokens) {
        HttpClient jdkClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(jdkClient);
        factory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.tokens = tokens;
    }

    @Retryable(
        includes = {ResourceAccessException.class, HttpServerErrorException.class,
                    HttpClientErrorException.TooManyRequests.class},
        excludes = HttpServerErrorException.NotImplemented.class,
        maxRetriesString = "${job-offer-service.retry.max-retries}",
        delayString = "${job-offer-service.retry.delay-ms}",
        multiplierString = "${job-offer-service.retry.multiplier}",
        maxDelayString = "${job-offer-service.retry.max-delay-ms}")
    public void renameCompanyOffers(UUID companyId, String name) {
        http.put()
            .uri(RENAME_PATH, companyId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.tokenFor(TARGET_SERVICE))
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("name", name))
            .retrieve()
            .toBodilessEntity();
    }
}
