package com.uasz.alumni.joboffer.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** ALUM-273 : client réel contre un faux alumni-student-company-service. */
class CandidateCvsTest {

    private static final UUID USER = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
    private static final UUID CV_FR = UUID.fromString("0b8a3c1e-5d2f-4a7e-9c11-3f6d8e2a4b90");
    private static final UUID FILE = UUID.fromString("5f0c2d1a-8e3b-4c6d-9a7f-1b2c3d4e5f60");
    private static final String TOKEN = "Bearer jeton-du-candidat";

    private HttpServer server;
    private final List<String[]> received = new CopyOnWriteArrayList<>(); // {chemin, Authorization}
    private volatile boolean noFile;

    @Configuration
    @EnableResilientMethods
    static class ResilienceOnly {
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1", exchange -> {
            String path = exchange.getRequestURI().getPath();
            received.add(new String[] {path, exchange.getRequestHeaders().getFirst("Authorization")});
            int status = 200;
            String json;
            if (path.endsWith("/cvs")) {
                json = "[{\"id\":\"" + CV_FR + "\",\"title\":\"Dev\",\"language\":\"Français\"}]";
            } else if (noFile) {
                status = 404;
                json = "{\"code\":\"CV_FILE_NOT_FOUND\",\"message\":\"x\"}";
            } else {
                json = "{\"id\":\"" + FILE + "\",\"fileName\":\"cv.pdf\",\"sizeBytes\":10}";
            }
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", TOKEN);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void stop() {
        RequestContextHolder.resetRequestAttributes();
        server.stop(0);
    }

    private void withClient(Consumer<CandidateCvs> test) {
        new ApplicationContextRunner()
                .withInitializer(context -> context.getBeanFactory()
                        .setConversionService(ApplicationConversionService.getSharedInstance()))
                .withUserConfiguration(ResilienceOnly.class, CandidateCvs.class)
                .withPropertyValues(
                        "company.base-url=http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                        "company.connect-timeout=1s",
                        "company.read-timeout=1s",
                        "company.retry.max-retries=1",
                        "company.retry.delay-ms=10",
                        "company.retry.multiplier=2",
                        "company.retry.max-delay-ms=50")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    test.accept(context.getBean(CandidateCvs.class));
                });
    }

    @Test
    void reconnaitLesVersionsDuCandidat_avecSonJeton() {
        withClient(cvs -> {
            assertThat(cvs.ownsCv(USER, CV_FR)).isTrue();
            assertThat(cvs.ownsCv(USER, UUID.randomUUID())).isFalse();
        });
        assertThat(received.getFirst()).containsExactly("/v1/students/" + USER + "/cvs", TOKEN);
    }

    @Test
    void reconnaitSonCvImporte_etRienQuandIlNEnAPas() {
        withClient(cvs -> {
            assertThat(cvs.ownsFile(FILE)).isTrue();
            assertThat(cvs.ownsFile(UUID.randomUUID())).isFalse();
            noFile = true;
            assertThat(cvs.ownsFile(FILE)).isFalse();
        });
        assertThat(received.getFirst()[0]).isEqualTo("/v1/cv-files/mine");
    }
}
