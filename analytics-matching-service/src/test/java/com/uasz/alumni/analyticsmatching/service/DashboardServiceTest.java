package com.uasz.alumni.analyticsmatching.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.uasz.alumni.analyticsmatching.service.DashboardStatsDataSource.PlatformCounts;
import com.uasz.alumni.analyticsmatching.spi.model.DashboardStats;
import com.uasz.alumni.analyticsmatching.spi.model.InsertionReportResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class DashboardServiceTest {

    private final InsertionReportService rapport = mock(InsertionReportService.class);

    {
        when(rapport.buildReport(null, null)).thenReturn(new InsertionReportResponse().overallInsertionRate(88.9f));
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration d) {
            this.current = this.current.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    @Test
    void calculeStatistiquesEtTauxInsertion() {
        DashboardStatsDataSource source = mock(DashboardStatsDataSource.class);
        when(source.fetchCounts()).thenReturn(new PlatformCounts(200, 177, 150, 40, 35, 65));
        MutableClock clock = new MutableClock(Instant.parse("2026-11-24T12:00:00Z"));
        DashboardService service = new DashboardService(source, rapport, Duration.ofMinutes(5), clock);

        DashboardStats stats = service.getStats();

        assertEquals(200, stats.getAlumniCount());
        assertEquals(150, stats.getStudentCount());
        assertEquals(40, stats.getCompanyCount());
        // taux du rapport d'insertion, et non employedAlumniCount / alumniCount (88,5 %)
        assertEquals(88.9f, stats.getInsertionRate());
        assertEquals(35, stats.getInternshipCount());
        assertEquals(65, stats.getJobOfferCount());
        assertNotNull(stats.getUpdatedAt());
    }

    @Test
    void leConstructeurDeProductionUtiliseLHorlogeSysteme() {
        DashboardStatsDataSource source = mock(DashboardStatsDataSource.class);
        when(source.fetchCounts()).thenReturn(new PlatformCounts(1, 2, 3, 4, 5, 6));

        DashboardStats stats = new DashboardService(source, rapport, null).getStats();

        org.assertj.core.api.Assertions.assertThat(stats.getInsertionRate()).isEqualTo(88.9f);
        org.assertj.core.api.Assertions.assertThat(stats.getUpdatedAt()).isNotNull();
    }

    @Test
    void leTauxEstCeluiDuRapportDInsertion() {
        DashboardStatsDataSource source = mock(DashboardStatsDataSource.class);
        when(source.fetchCounts()).thenReturn(new PlatformCounts(10, 10, 10, 5, 2, 3));
        when(rapport.buildReport(null, null)).thenReturn(new InsertionReportResponse().overallInsertionRate(100.0f));
        DashboardService service = new DashboardService(source, rapport, Duration.ZERO, Clock.systemUTC());

        assertEquals(100.0f, service.getStats().getInsertionRate());
        verify(rapport).buildReport(null, null);
    }

    @Test
    void utiliseLeCachePendantLeTtlEtRecalculeApresExpiration() {
        DashboardStatsDataSource source = mock(DashboardStatsDataSource.class);
        when(source.fetchCounts())
                .thenReturn(new PlatformCounts(100, 80, 50, 10, 5, 15))
                .thenReturn(new PlatformCounts(105, 84, 52, 11, 6, 16));
        MutableClock clock = new MutableClock(Instant.parse("2026-11-24T12:00:00Z"));
        DashboardService service = new DashboardService(source, rapport, Duration.ofMinutes(5), clock);

        DashboardStats first = service.getStats();
        clock.advance(Duration.ofMinutes(2));
        DashboardStats cached = service.getStats();
        assertEquals(first.getAlumniCount(), cached.getAlumniCount());
        verify(source, times(1)).fetchCounts();

        clock.advance(Duration.ofMinutes(4));
        DashboardStats refreshed = service.getStats();
        assertEquals(105, refreshed.getAlumniCount());
        verify(source, times(2)).fetchCounts();
    }
}
