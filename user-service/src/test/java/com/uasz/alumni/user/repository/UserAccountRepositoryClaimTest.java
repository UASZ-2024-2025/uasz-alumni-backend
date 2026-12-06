package com.uasz.alumni.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.uasz.alumni.user.model.UserAccount;
import com.uasz.alumni.user.spi.model.RoleName;
import com.uasz.alumni.user.spi.model.UserStatus;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

/** Réservation atomique de l'email « compte existant » (ALUM-271) : une seule réussit par période. */
@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:users;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"})
class UserAccountRepositoryClaimTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final Duration HOUR = Duration.ofHours(1);

    @Autowired UserAccountRepository users;

    @Test
    void onlyOneClaimSucceedsPerHour() {
        users.saveAndFlush(new UserAccount("awa@uasz.sn", "H", "Awa", "Diop", RoleName.ETUDIANT, UserStatus.ACTIF, NOW));

        assertThat(users.claimAccountExistsMail("awa@uasz.sn", NOW, NOW.minus(HOUR))).isEqualTo(1);
        assertThat(users.claimAccountExistsMail("awa@uasz.sn", NOW.plusSeconds(60), NOW.plusSeconds(60).minus(HOUR))).isZero();

        Instant later = NOW.plus(HOUR).plusSeconds(1);
        assertThat(users.claimAccountExistsMail("awa@uasz.sn", later, later.minus(HOUR))).isEqualTo(1);
    }

    @Test
    void anUnknownAddressClaimsNothing() {
        assertThat(users.claimAccountExistsMail("inconnu@uasz.sn", NOW, NOW.minus(HOUR))).isZero();
    }
}
