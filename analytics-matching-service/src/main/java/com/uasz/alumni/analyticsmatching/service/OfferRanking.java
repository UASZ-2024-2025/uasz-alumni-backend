package com.uasz.alumni.analyticsmatching.service;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;

/**
 * Ordre des offres recommandées (ALUM-279) : la pertinence ({@link MatchScoreCalculator}) pondérée par la
 * fraîcheur de l'offre, comme les recommandations d'emploi de LinkedIn. Calcul pur, l'heure est passée en paramètre.
 * <pre>
 *   fraîcheur = 1 jusqu'à 7 jours, puis décroissance linéaire jusqu'à 0 à 30 jours
 *   rang      = 0,85 × pertinence + 15 × fraîcheur
 * </pre>
 * Voir {@code docs/matching.md}, section « Classement des offres recommandées ».
 */
final class OfferRanking {

    static final int FULL_FRESHNESS_DAYS = 7;
    static final int STALE_DAYS = 30;
    static final double UNKNOWN_FRESHNESS = 0.5;
    static final double RELEVANCE_WEIGHT = 0.85;
    static final double FRESHNESS_WEIGHT = 15;

    private static final double SECONDS_PER_DAY = Duration.ofDays(1).toSeconds();

    private OfferRanking() { }

    /** Entre 0 et 1 ; date inconnue : {@value #UNKNOWN_FRESHNESS} ; date future : offre neuve. */
    static double freshness(OffsetDateTime publishedAt, Instant now) {
        if (publishedAt == null) {
            return UNKNOWN_FRESHNESS;
        }
        double ageDays = Duration.between(publishedAt.toInstant(), now).toSeconds() / SECONDS_PER_DAY;
        if (ageDays <= FULL_FRESHNESS_DAYS) {
            return 1.0;
        }
        if (ageDays >= STALE_DAYS) {
            return 0.0;
        }
        return 1.0 - (ageDays - FULL_FRESHNESS_DAYS) / (STALE_DAYS - FULL_FRESHNESS_DAYS);
    }

    static double rank(int matchScore, double freshness) {
        return RELEVANCE_WEIGHT * matchScore + FRESHNESS_WEIGHT * freshness;
    }
}
