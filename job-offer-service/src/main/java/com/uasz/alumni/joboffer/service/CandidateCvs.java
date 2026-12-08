package com.uasz.alumni.joboffer.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * ALUM-273 : vérifie qu'un CV joint à une candidature appartient bien au candidat, auprès
 * d'alumni-student-company-service, avec le jeton du candidat (ADR-0006).
 *
 * <ul>
 *   <li>Version de son CV de la plateforme : {@code GET /students/{id}/cvs} (l'auteur voit toutes ses versions).</li>
 *   <li>CV importé : {@code GET /cv-files/mine}, son dernier PDF importé.</li>
 *   <li>Mêmes timeouts et retry que {@link StudentDirectory} ; une erreur de communication remonte telle quelle.</li>
 * </ul>
 */
@Component
public class CandidateCvs {

    static final String CVS_PATH = "/students/{id}/cvs";
    static final String MY_FILE_PATH = "/cv-files/mine";

    private final RestClient http;

    public CandidateCvs(@Value("${company.base-url}") String baseUrl,
                        @Value("${company.connect-timeout}") Duration connectTimeout,
                        @Value("${company.read-timeout}") Duration readTimeout) {
        HttpClient jdkClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(jdkClient);
        factory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    /** Vrai si {@code cvId} est une version du CV de la plateforme du candidat {@code userId}. */
    @Retryable(
        includes = {ResourceAccessException.class, HttpServerErrorException.class,
                    HttpClientErrorException.TooManyRequests.class},
        excludes = HttpServerErrorException.NotImplemented.class,
        maxRetriesString = "${company.retry.max-retries}",
        delayString = "${company.retry.delay-ms}",
        multiplierString = "${company.retry.multiplier}",
        maxDelayString = "${company.retry.max-delay-ms}")
    public boolean ownsCv(UUID userId, UUID cvId) {
        try {
            List<Ref> cvs = http.get()
                    .uri(CVS_PATH, userId)
                    .header(HttpHeaders.AUTHORIZATION, currentAuthorization())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            return cvs != null && cvs.stream().anyMatch(cv -> Objects.equals(cv.id(), cvId));
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        }
    }

    /** Vrai si {@code fileId} est le CV importé du candidat connecté. */
    @Retryable(
        includes = {ResourceAccessException.class, HttpServerErrorException.class,
                    HttpClientErrorException.TooManyRequests.class},
        excludes = HttpServerErrorException.NotImplemented.class,
        maxRetriesString = "${company.retry.max-retries}",
        delayString = "${company.retry.delay-ms}",
        multiplierString = "${company.retry.multiplier}",
        maxDelayString = "${company.retry.max-delay-ms}")
    public boolean ownsFile(UUID fileId) {
        try {
            Ref file = http.get()
                    .uri(MY_FILE_PATH)
                    .header(HttpHeaders.AUTHORIZATION, currentAuthorization())
                    .retrieve()
                    .body(Ref.class);
            return file != null && Objects.equals(file.id(), fileId);
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        }
    }

    /** Seul l'identifiant nous intéresse dans {@code CvResponse} et {@code CvFile}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Ref(UUID id) { }

    /** En-tête Authorization de la requête en cours (déjà validé par le filtre JWT). */
    private static String currentAuthorization() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            String header = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null) {
                return header;
            }
        }
        throw new IllegalStateException("Aucun jeton à propager : appel hors requête HTTP");
    }
}
