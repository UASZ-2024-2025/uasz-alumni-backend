package com.uasz.alumni.analyticsmatching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

import com.uasz.alumni.analyticsmatching.client.JobOffersClient;
import com.uasz.alumni.analyticsmatching.client.StudentProfilesClient;
import com.uasz.alumni.analyticsmatching.exceptions.ApiException;
import com.uasz.alumni.joboffer.spi.model.JobOffer;
import com.uasz.alumni.alumnistudentcompany.spi.model.StudentProfile;

class HttpSkillsDataSourceTest {

    private final JobOffersClient offers = mock(JobOffersClient.class);
    private final StudentProfilesClient students = mock(StudentProfilesClient.class);
    private final HttpSkillsDataSource source = new HttpSkillsDataSource(offers, students);

    @Test
    void litLesCompetencesDesOffresEtDesEtudiants() {
        when(offers.listOpen()).thenReturn(List.of(new JobOffer().requiredSkills(List.of("Java"))));
        when(students.listAll()).thenReturn(List.of(new StudentProfile().skills(List.of("React")), new StudentProfile().skills(null)));

        assertThat(source.skillsRequiredByOffers()).containsExactly(List.of("Java"));
        assertThat(source.skillsOfStudentsAndAlumni()).containsExactly(List.of("React"), List.of());
    }

    @Test
    void unServiceInjoignableDonneUn503() {
        when(offers.listOpen()).thenThrow(new ResourceAccessException("hors ligne"));
        when(students.listAll()).thenThrow(new ResourceAccessException("hors ligne"));

        assertThatThrownBy(source::skillsRequiredByOffers).isInstanceOf(ApiException.class);
        assertThatThrownBy(source::skillsOfStudentsAndAlumni).isInstanceOf(ApiException.class);
    }
}
