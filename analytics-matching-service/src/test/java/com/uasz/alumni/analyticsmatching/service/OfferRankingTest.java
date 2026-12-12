package com.uasz.alumni.analyticsmatching.service;

import static com.uasz.alumni.analyticsmatching.service.OfferRanking.freshness;
import static com.uasz.alumni.analyticsmatching.service.OfferRanking.rank;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class OfferRankingTest {

    private final Instant now = Instant.parse("2026-12-12T12:00:00Z");

    private OffsetDateTime ago(Duration age) {
        return now.minus(age).atOffset(ZoneOffset.UTC);
    }

    @Test
    void fraicheurPleineJusquA7Jours() {
        assertThat(freshness(ago(Duration.ofDays(7)), now)).isEqualTo(1.0);
        assertThat(freshness(ago(Duration.ofHours(1)), now)).isEqualTo(1.0);
    }

    @Test
    void fraicheurDecroitLineairementEntre7Et30Jours() {
        assertThat(freshness(ago(Duration.ofHours(444)), now)).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void fraicheurNulleA30JoursEtAuDela() {
        assertThat(freshness(ago(Duration.ofDays(30)), now)).isEqualTo(0.0);
        assertThat(freshness(ago(Duration.ofDays(45)), now)).isEqualTo(0.0);
    }

    @Test
    void dateInconnueNeutre() {
        assertThat(freshness(null, now)).isEqualTo(0.5);
    }

    @Test
    void dateFutureComptePourNeuve() {
        assertThat(freshness(ago(Duration.ofDays(-2)), now)).isEqualTo(1.0);
    }

    @Test
    void offreTresPertinenteAnciennePasseDevantRecentePeuPertinente() {
        double ancienne = rank(90, freshness(ago(Duration.ofDays(45)), now));
        double recente = rank(55, freshness(ago(Duration.ofDays(2)), now));

        assertThat(ancienne).isCloseTo(76.5, within(1e-9));
        assertThat(recente).isCloseTo(61.75, within(1e-9));
        assertThat(ancienne).isGreaterThan(recente);
    }
}
