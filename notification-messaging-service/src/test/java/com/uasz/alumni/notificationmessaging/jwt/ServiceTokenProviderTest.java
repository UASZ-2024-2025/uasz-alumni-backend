package com.uasz.alumni.notificationmessaging.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class ServiceTokenProviderTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef0123456789abcdef".getBytes());

    @Test
    void aMissingServiceIssuerIsRefusedAtStartup() {
        assertThatThrownBy(() -> new ServiceTokenProvider(SECRET, "alumni-uasz", " ", "svc", Duration.ofMinutes(5)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theServiceIssuerMustDifferFromTheUserIssuer() {
        assertThatThrownBy(() -> new ServiceTokenProvider(SECRET, "alumni-uasz", "alumni-uasz", "svc", Duration.ofMinutes(5)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theTokenIsReusedUntilItNearlyExpires() {
        ServiceTokenProvider provider = new ServiceTokenProvider(SECRET, "alumni-uasz", "alumni-uasz-internal", "svc",
                Duration.ofMinutes(5));

        assertThat(provider.tokenFor("user-service")).isEqualTo(provider.tokenFor("user-service"))
                .isNotEqualTo(provider.tokenFor("job-offer-service"));
    }
}
