package com.uasz.alumni.analyticsmatching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.uasz.alumni.alumnistudentcompany.spi.model.AvailabilityStatus;
import com.uasz.alumni.alumnistudentcompany.spi.model.StudentProfile;
import com.uasz.alumni.analyticsmatching.client.JobOffersClient;
import com.uasz.alumni.analyticsmatching.client.StudentProfilesClient;
import com.uasz.alumni.analyticsmatching.exceptions.ApiException;
import com.uasz.alumni.analyticsmatching.security.AuthenticatedUser;
import com.uasz.alumni.analyticsmatching.spi.model.OfferMatchResult;
import com.uasz.alumni.joboffer.spi.model.JobOffer;
import com.uasz.alumni.joboffer.spi.model.OfferType;
import com.uasz.alumni.joboffer.spi.model.RemoteType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;

class OfferMatchingServiceTest {

    private final StudentProfilesClient students = mock(StudentProfilesClient.class);
    private final JobOffersClient offers = mock(JobOffersClient.class);
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
    private final OfferMatchingService service =
            new OfferMatchingService(students, offers, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID userId = UUID.randomUUID();
    private final UUID profileId = UUID.randomUUID();
    private final AuthenticatedUser student = new AuthenticatedUser(userId, "etu@uasz.sn", "ETUDIANT");
    private final AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin@uasz.sn", "ADMINISTRATEUR");

    private final JobOffer javaJob = offer("Développeur Java", OfferType.JOB, "Java", "Spring Boot");
    private final JobOffer reactInternship = offer("Stage front", OfferType.INTERNSHIP, "React", "TypeScript");
    private final JobOffer partial = offer("Back-end", OfferType.JOB, "Java", "Kafka");

    @BeforeEach
    void setUp() {
        StudentProfile profile = new StudentProfile().id(profileId).userId(userId)
                .skills(List.of("java", "spring boot")).interests(List.of())
                .availabilityStatus(AvailabilityStatus.AVAILABLE_FOR_JOB);
        when(students.find(profileId)).thenReturn(Optional.of(profile));
        when(students.find(userId)).thenReturn(Optional.of(profile));
        when(offers.listOpen()).thenReturn(List.of(reactInternship, partial, javaJob));
        when(offers.appliedOfferIds(userId)).thenReturn(Set.of());
    }

    @Test
    void offresAuDessusDuSeuilTrieesParScoreDecroissant() {
        List<OfferMatchResult> results = service.matchingOffers(profileId, 50, student);

        assertThat(results).extracting(OfferMatchResult::getOfferTitle).containsExactly("Développeur Java", "Back-end");
        assertThat(results).allSatisfy(r -> assertThat(r.getMatchScore()).isGreaterThanOrEqualTo(50));
        // 70 (compétences) + 10 (aucun intérêt déclaré : neutre) + 10 (disponible pour un emploi)
        assertThat(results.getFirst().getMatchScore()).isEqualTo(90);
        assertThat(results.get(1).getMatchingSkills()).containsExactly("Java");
        assertThat(results.get(1).getMissingSkills()).containsExactly("Kafka");
    }

    @Test
    void aucunSeuilParDefaut_offresSansPointCommunExclues() {
        // « Stage front » : aucune compétence ni aucun intérêt en commun (score 13), exclue même sans seuil
        assertThat(service.matchingOffers(userId, null, student))
                .extracting(OfferMatchResult::getOfferTitle).containsExactly("Développeur Java", "Back-end");
    }

    @Test
    void minScoreExpliciteFiltreToujours() {
        assertThat(service.matchingOffers(profileId, 60, student))
                .extracting(OfferMatchResult::getOfferTitle).containsExactly("Développeur Java");
    }

    @Test
    void administrateurConsulteNImporteQuelEtudiant() {
        assertThat(service.matchingOffers(profileId, 0, admin)).hasSize(2);
    }

    @Test
    void offresDejaPostuleesExclues() {
        when(offers.appliedOfferIds(userId)).thenReturn(Set.of(javaJob.getId()));

        assertThat(service.matchingOffers(profileId, null, admin))
                .extracting(OfferMatchResult::getOfferTitle).containsExactly("Back-end");
    }

    @Test
    void offresExpireesExclues() {
        partial.deadline(LocalDate.parse("2026-12-11"));
        javaJob.deadline(LocalDate.parse("2026-12-12"));

        assertThat(service.matchingOffers(profileId, null, student))
                .extracting(OfferMatchResult::getOfferTitle).containsExactly("Développeur Java");
    }

    @Test
    void offreSansCompetenceExigeeMaisInteretRetrouveGardee() {
        StudentProfile curious = new StudentProfile().id(profileId).userId(userId)
                .skills(List.of("java")).interests(List.of("Cloud"));
        when(students.find(profileId)).thenReturn(Optional.of(curious));
        JobOffer cloud = offer("Ingénieur Cloud", OfferType.JOB);
        when(offers.listOpen()).thenReturn(List.of(cloud, reactInternship));

        assertThat(service.matchingOffers(profileId, null, student)).singleElement().satisfies(r -> {
            assertThat(r.getOfferTitle()).isEqualTo("Ingénieur Cloud");
            assertThat(r.getMatchingInterests()).containsExactly("Cloud");
        });
    }

    @Test
    void offreTresPertinenteAnciennePasseDevantRecentePeuPertinente() {
        javaJob.createdAt(daysAgo(45));  // 90 → rang 76,5
        partial.createdAt(daysAgo(2));   // 55 → rang 61,75

        assertThat(service.matchingOffers(profileId, null, student))
                .extracting(OfferMatchResult::getOfferTitle).containsExactly("Développeur Java", "Back-end");
    }

    @Test
    void aPertinenceEgaleLaPlusRecenteDAbord() {
        JobOffer older = offer("Java senior", OfferType.JOB, "Java", "Spring Boot").createdAt(daysAgo(6));
        JobOffer newer = offer("Java junior", OfferType.JOB, "Java", "Spring Boot").createdAt(daysAgo(1));
        when(offers.listOpen()).thenReturn(List.of(older, newer));

        assertThat(service.matchingOffers(profileId, null, student))
                .extracting(OfferMatchResult::getOfferTitle).containsExactly("Java junior", "Java senior");
    }

    @Test
    void cinquanteResultatsAuPlus() {
        List<JobOffer> many = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            many.add(offer("Offre " + i, OfferType.JOB, "Java"));
        }
        when(offers.listOpen()).thenReturn(many);

        assertThat(service.matchingOffers(profileId, null, student)).hasSize(50);
    }

    @Test
    void champsDeContexteRemplis() {
        OffsetDateTime published = daysAgo(3);
        javaJob.location("Dakar").remoteType(RemoteType.HYBRID).createdAt(published)
                .deadline(LocalDate.parse("2026-12-20"));

        OfferMatchResult first = service.matchingOffers(profileId, null, student).getFirst();

        assertThat(first.getOfferTitle()).isEqualTo("Développeur Java");
        assertThat(first.getOfferType()).hasToString("JOB");
        assertThat(first.getLocation()).isEqualTo("Dakar");
        assertThat(first.getRemoteType()).hasToString("HYBRID");
        assertThat(first.getPublishedAt()).isEqualTo(published);
        assertThat(first.getDeadline()).isEqualTo(LocalDate.parse("2026-12-20"));
        assertThat(first.getMatchingInterests()).isEmpty();
        assertThat(first.getAvailabilityMatch()).isTrue();
    }

    @Test
    void candidaturesInjoignablesRecoit503() {
        when(offers.appliedOfferIds(userId)).thenThrow(new ResourceAccessException("timeout"));
        assertThatThrownBy(() -> service.matchingOffers(profileId, null, student))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void autreEtudiantRecoit403() {
        AuthenticatedUser other = new AuthenticatedUser(UUID.randomUUID(), "autre@uasz.sn", "ETUDIANT");
        assertThatThrownBy(() -> service.matchingOffers(profileId, 50, other))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void autreRoleRecoit403SansAppelDistant() {
        AuthenticatedUser recruiter = new AuthenticatedUser(UUID.randomUUID(), "rh@uasz.sn", "ENTREPRISE");
        assertThatThrownBy(() -> service.matchingOffers(profileId, 50, recruiter))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(students, offers);
    }

    @Test
    void etudiantInconnuRecoit404() {
        UUID unknown = UUID.randomUUID();
        when(students.find(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.matchingOffers(unknown, 50, admin))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void minScoreHorsBornesRecoit400() {
        assertThatThrownBy(() -> service.matchingOffers(profileId, 101, student))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void serviceSourceInjoignableRecoit503() {
        when(offers.listOpen()).thenThrow(new ResourceAccessException("timeout"));
        assertThatThrownBy(() -> service.matchingOffers(profileId, 50, student))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    private static OffsetDateTime daysAgo(int days) {
        return NOW.minusSeconds(days * 86_400L).atOffset(ZoneOffset.UTC);
    }

    private static JobOffer offer(String title, OfferType type, String... skills) {
        return new JobOffer().id(UUID.randomUUID()).title(title).type(type).companyName("Gainde 2000")
                .requiredSkills(List.of(skills));
    }
}
