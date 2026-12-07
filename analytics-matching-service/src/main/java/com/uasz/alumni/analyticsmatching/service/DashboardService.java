package com.uasz.alumni.analyticsmatching.service;

import com.uasz.alumni.analyticsmatching.service.DashboardStatsDataSource.PlatformCounts;
import com.uasz.alumni.analyticsmatching.spi.model.DashboardStats;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * ALUM-182 : calcul et mise en cache courte durée des statistiques globales du tableau de bord administrateur.
 * Le taux d'insertion est le taux global du rapport d'insertion (ALUM-183) : une seule règle de calcul, sinon le
 * tableau de bord et le rapport affiché juste en dessous donnent deux chiffres différents.
 */
@Service
public class DashboardService {

    private final DashboardStatsDataSource dataSource;
    private final InsertionReportService insertionReport;
    private final Duration cacheTtl;
    private final Clock clock;
    private final AtomicReference<CachedStats> cache = new AtomicReference<>();

    @Autowired
    public DashboardService(DashboardStatsDataSource dataSource, InsertionReportService insertionReport,
                            @Value("${analytics.dashboard.cache-ttl:PT5M}") Duration cacheTtl) {
        this(dataSource, insertionReport, cacheTtl, Clock.systemUTC());
    }

    DashboardService(DashboardStatsDataSource dataSource, InsertionReportService insertionReport,
                     Duration cacheTtl, Clock clock) {
        this.dataSource = dataSource;
        this.insertionReport = insertionReport;
        this.cacheTtl = cacheTtl == null ? Duration.ZERO : cacheTtl;
        this.clock = clock;
    }

    public DashboardStats getStats() {
        Instant now = clock.instant();
        CachedStats current = cache.get();
        if (current != null && !cacheTtl.isZero() && !cacheTtl.isNegative()
                && current.expiresAt().isAfter(now)) {
            return current.stats();
        }
        synchronized (this) {
            now = clock.instant();
            current = cache.get();
            if (current != null && !cacheTtl.isZero() && !cacheTtl.isNegative()
                    && current.expiresAt().isAfter(now)) {
                return current.stats();
            }
            DashboardStats computed = compute(now);
            if (!cacheTtl.isZero() && !cacheTtl.isNegative()) {
                cache.set(new CachedStats(computed, now.plus(cacheTtl)));
            }
            return computed;
        }
    }

    private DashboardStats compute(Instant now) {
        PlatformCounts counts = dataSource.fetchCounts();
        float insertionRate = insertionReport.buildReport(null, null).getOverallInsertionRate();

        return new DashboardStats()
                .alumniCount(counts.alumniCount())
                .studentCount(counts.studentCount())
                .companyCount(counts.companyCount())
                .insertionRate(insertionRate)
                .internshipCount(counts.internshipCount())
                .jobOfferCount(counts.jobOfferCount())
                .updatedAt(OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
    }

    private record CachedStats(DashboardStats stats, Instant expiresAt) {
    }
}
