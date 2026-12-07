package com.uasz.alumni.joboffer.jwt;

import static org.assertj.core.api.Assertions.assertThat;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import org.junit.jupiter.api.Test;

/** Jetons de service reçus d'un autre microservice (ADR-0010, ALUM-271). */
class ServiceTokenTest {

    @Test
    void lEmetteurDesJetonsDeServiceDoitDifferer() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> new JwtService("c2VjcmV0", "alumni-uasz-user", "alumni-uasz-user", "job-offer-service"))
                .isInstanceOf(IllegalStateException.class);
    }

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());
    private final JwtService service =
            new JwtService(SECRET, "alumni-uasz-user", "alumni-uasz-internal", "job-offer-service");

    private static String token(String issuer, String role, String audience) {
        return Jwts.builder().issuer(issuer).subject("alumni-student-company-service").claim("role", role)
                .audience().add(audience).and()
                .issuedAt(new Date()).expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(SECRET))).compact();
    }

    @Test
    void unJetonDeServicePourCeServiceDonneLeRoleService() {
        assertThat(service.parse(token("alumni-uasz-internal", "SERVICE", "job-offer-service")))
                .hasValueSatisfying(u -> assertThat(u.role()).isEqualTo("SERVICE"));
    }

    @Test
    void unJetonDeServicePourUnAutreServiceEstRefuse() {
        assertThat(service.parse(token("alumni-uasz-internal", "SERVICE", "user-service"))).isEmpty();
    }

    @Test
    void unJetonUtilisateurNePeutPasPorterLeRoleService() {
        assertThat(service.parse(token("alumni-uasz-user", "SERVICE", "job-offer-service"))).isEmpty();
    }
}
