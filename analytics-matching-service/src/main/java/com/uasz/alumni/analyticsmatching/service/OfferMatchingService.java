package com.uasz.alumni.analyticsmatching.service;

import com.uasz.alumni.alumnistudentcompany.spi.model.StudentProfile;
import com.uasz.alumni.analyticsmatching.client.JobOffersClient;
import com.uasz.alumni.analyticsmatching.client.StudentProfilesClient;
import com.uasz.alumni.analyticsmatching.exceptions.ApiException;
import com.uasz.alumni.analyticsmatching.security.AuthenticatedUser;
import com.uasz.alumni.analyticsmatching.service.MatchScoreCalculator.MatchScore;
import com.uasz.alumni.analyticsmatching.spi.model.MatchOfferType;
import com.uasz.alumni.analyticsmatching.spi.model.MatchRemoteType;
import com.uasz.alumni.analyticsmatching.spi.model.OfferMatchResult;
import com.uasz.alumni.joboffer.spi.model.JobOffer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/**
 * Offres recommandées à un étudiant (ALUM-180, classement « à la LinkedIn » ALUM-279).
 *
 * <p>Offres ouvertes, sans celles où l'étudiant a déjà postulé, celles dont la date limite est passée et celles
 * sans aucune compétence ni aucun intérêt en commun ; classées par pertinence ({@link MatchScoreCalculator})
 * pondérée par la fraîcheur ({@link OfferRanking}) ; {@value #MAX_RESULTS} au plus. {@code minScore}, s'il est
 * fourni, filtre en plus sur la pertinence. Les données sont lues à chaque appel auprès
 * d'alumni-student-company-service et de job-offer-service, avec le JWT de l'appelant.
 *
 * <p>Accès : l'étudiant pour lui-même, ou un administrateur.
 */
@Service
public class OfferMatchingService {

    static final int MAX_RESULTS = 50;
    private static final String STUDENT = "ETUDIANT";
    private static final String ADMIN = "ADMINISTRATEUR";

    private final StudentProfilesClient students;
    private final JobOffersClient offers;
    private final Clock clock;

    @Autowired
    public OfferMatchingService(StudentProfilesClient students, JobOffersClient offers) {
        this(students, offers, Clock.systemUTC());
    }

    OfferMatchingService(StudentProfilesClient students, JobOffersClient offers, Clock clock) {
        this.students = students;
        this.offers = offers;
        this.clock = clock;
    }

    public List<OfferMatchResult> matchingOffers(UUID studentId, Integer minScore, AuthenticatedUser caller) {
        Integer threshold = minScore == null ? null : MatchingSupport.threshold(minScore, 0);
        boolean admin = ADMIN.equals(caller.role());
        if (!admin && !STUDENT.equals(caller.role())) {
            throw MatchingSupport.forbidden("Réservé à l'étudiant concerné et à l'administrateur");
        }
        try {
            StudentProfile student = students.find(studentId).orElseThrow(() -> new ApiException(
                    HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Étudiant introuvable : " + studentId));
            if (!admin && !caller.id().equals(student.getUserId())) {
                throw MatchingSupport.forbidden("Un étudiant ne consulte que ses propres recommandations");
            }
            Set<UUID> applied = offers.appliedOfferIds(student.getUserId());
            Instant now = clock.instant();
            LocalDate today = LocalDate.ofInstant(now, clock.getZone());
            MatchScoreCalculator.StudentProfileData profile = MatchingSupport.profileData(student);
            return offers.listOpen().stream()
                    .filter(offer -> !applied.contains(offer.getId()))
                    .filter(offer -> offer.getDeadline() == null || !offer.getDeadline().isBefore(today))
                    .map(offer -> new Ranked(offer, MatchScoreCalculator.compute(profile, MatchingSupport.offerData(offer)), now))
                    .filter(Ranked::hasCommonGround)
                    .filter(r -> threshold == null || r.score().matchScore() >= threshold)
                    .sorted(Comparator.comparingDouble(Ranked::rank).reversed()
                            .thenComparing(r -> r.offer().getCreatedAt(),
                                    Comparator.nullsLast(Comparator.<OffsetDateTime>reverseOrder()))
                            .thenComparing(r -> r.offer().getTitle(), Comparator.nullsLast(Comparator.<String>naturalOrder())))
                    .limit(MAX_RESULTS)
                    .map(OfferMatchingService::toResult)
                    .toList();
        } catch (RestClientException e) {
            throw MatchingSupport.upstreamUnavailable();
        }
    }

    private record Ranked(JobOffer offer, MatchScore score, double rank) {
        Ranked(JobOffer offer, MatchScore score, Instant now) {
            this(offer, score, OfferRanking.rank(score.matchScore(), OfferRanking.freshness(offer.getCreatedAt(), now)));
        }

        boolean hasCommonGround() {
            return !score.matchingSkills().isEmpty() || !score.matchingInterests().isEmpty();
        }
    }

    private static OfferMatchResult toResult(Ranked ranked) {
        JobOffer offer = ranked.offer();
        MatchScore score = ranked.score();
        return new OfferMatchResult()
                .offerId(offer.getId())
                .offerTitle(offer.getTitle())
                .companyName(offer.getCompanyName())
                .matchScore(score.matchScore())
                .matchingSkills(score.matchingSkills())
                .missingSkills(score.missingSkills())
                .matchingInterests(score.matchingInterests())
                .availabilityMatch(score.availabilityScore() == 1.0)
                .offerType(offer.getType() == null ? null : MatchOfferType.fromValue(offer.getType().getValue()))
                .location(offer.getLocation())
                .remoteType(offer.getRemoteType() == null ? null
                        : MatchRemoteType.fromValue(offer.getRemoteType().getValue()))
                .publishedAt(offer.getCreatedAt())
                .deadline(offer.getDeadline());
    }
}
