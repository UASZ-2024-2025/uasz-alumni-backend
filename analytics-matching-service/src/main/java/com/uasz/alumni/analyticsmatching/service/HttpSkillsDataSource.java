package com.uasz.alumni.analyticsmatching.service;

import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import com.uasz.alumni.analyticsmatching.client.JobOffersClient;
import com.uasz.alumni.analyticsmatching.client.StudentProfilesClient;

/**
 * Hors profils local/dev : la demande vient des offres ouvertes (job-offer-service), l'offre des profils
 * d'alumni-student-company-service, lus avec le JWT de l'appelant (ALUM-83). Service injoignable : 503.
 *
 * <p>Seuls les profils étudiants portent des compétences : les fiches Alumni n'en ont pas au contrat.
 */
@Component
@Profile("!local & !dev")
public class HttpSkillsDataSource implements SkillsDataSource {

    private static final Logger log = LoggerFactory.getLogger(HttpSkillsDataSource.class);

    private final JobOffersClient offers;
    private final StudentProfilesClient students;

    public HttpSkillsDataSource(JobOffersClient offers, StudentProfilesClient students) {
        this.offers = offers;
        this.students = students;
    }

    @Override
    public List<List<String>> skillsRequiredByOffers() {
        try {
            return offers.listOpen().stream().map(o -> Objects.requireNonNullElse(o.getRequiredSkills(), List.<String>of())).toList();
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    @Override
    public List<List<String>> skillsOfStudentsAndAlumni() {
        try {
            return students.listAll().stream().map(s -> Objects.requireNonNullElse(s.getSkills(), List.<String>of())).toList();
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    private static RuntimeException unavailable(RestClientException e) {
        log.warn("Écart de compétences : lecture impossible : {}", e.toString());
        return MatchingSupport.upstreamUnavailable();
    }
}
