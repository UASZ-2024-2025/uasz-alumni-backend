package com.uasz.alumni.alumnistudentcompany.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.model.CompanyEntity;
import com.uasz.alumni.alumnistudentcompany.model.Recommendation;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.repository.CompanyRepository;
import com.uasz.alumni.alumnistudentcompany.repository.RecommendationRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.spi.model.ReceivedRecommendation;
import com.uasz.alumni.notificationmessaging.spi.model.NotificationType;
import com.uasz.alumni.notificationmessaging.spi.model.SendNotificationRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

class RecommendationServiceTest {

    private final RecommendationRepository repository = mock(RecommendationRepository.class);
    private final StudentProfileRepository students = mock(StudentProfileRepository.class);
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final AlumniRepository alumni = mock(AlumniRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final RecommendationService service =
            new RecommendationService(repository, students, companies, alumni, events);

    private final UUID companyId = UUID.randomUUID();
    private final UUID gestionnaire = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(repository.save(any(Recommendation.class))).thenAnswer(i -> i.getArgument(0));
        CompanyEntity company = entreprise(true);
        when(companies.findById(companyId)).thenReturn(Optional.of(company));
    }

    private CompanyEntity entreprise(boolean validee) {
        CompanyEntity c = mock(CompanyEntity.class);
        when(c.getId()).thenReturn(companyId);
        when(c.getOwnerId()).thenReturn(gestionnaire);
        when(c.isPartner()).thenReturn(validee);
        return c;
    }

    private StudentProfileEntity profil(UUID id, UUID userId) {
        StudentProfileEntity p = mock(StudentProfileEntity.class);
        when(p.getId()).thenReturn(id);
        when(p.getUserId()).thenReturn(userId);
        when(p.getFirstName()).thenReturn("Awa");
        when(p.getLastName()).thenReturn("Diop");
        when(p.getSpecialty()).thenReturn("Génie Logiciel");
        return p;
    }

    @Test
    void notifieLeCompteDeLEtudiantEtLeGestionnaireDeLEntreprise() {
        UUID alumniId = UUID.randomUUID();
        UUID profilId = UUID.randomUUID();
        UUID compte = UUID.randomUUID();
        StudentProfileEntity p = profil(profilId, compte);
        when(students.findById(profilId)).thenReturn(Optional.of(p));

        Recommendation r = service.recommander(alumniId, profilId, companyId, "Très bon profil");

        assertEquals(alumniId, r.getRecommenderId());
        assertEquals(profilId, r.getStudentId());
        verify(events).publishEvent(new RecommendationCreated(r.getId(), compte, gestionnaire));
    }

    @Test
    void accepteAussiLIdDuCompte() {
        UUID profilId = UUID.randomUUID();
        UUID compte = UUID.randomUUID();
        StudentProfileEntity p = profil(profilId, compte);
        when(students.findById(compte)).thenReturn(Optional.empty());
        when(students.findByUserId(compte)).thenReturn(Optional.of(p));

        Recommendation r = service.recommander(UUID.randomUUID(), compte, companyId, "ok");

        assertEquals(profilId, r.getStudentId());
    }

    @Test
    void refuseUnEtudiantInconnu() {
        UUID inconnu = UUID.randomUUID();
        when(students.findById(inconnu)).thenReturn(Optional.empty());
        when(students.findByUserId(inconnu)).thenReturn(Optional.empty());

        ApiException e = assertThrows(ApiException.class,
                () -> service.recommander(UUID.randomUUID(), inconnu, companyId, "ok"));

        assertEquals("STUDENT_NOT_FOUND", e.getCode());
        verify(repository, never()).save(any());
    }

    @Test
    void refuseLeProfilCvDUnAlumni() {
        UUID compte = UUID.randomUUID();
        when(students.findById(compte)).thenReturn(Optional.of(
                StudentProfileEntity.forAlumni(compte, "Awa", "Diop", "awa@uasz.sn")));

        ApiException e = assertThrows(ApiException.class,
                () -> service.recommander(UUID.randomUUID(), compte, companyId, "ok"));

        assertEquals("STUDENT_NOT_FOUND", e.getCode());
        verify(repository, never()).save(any());
    }

    @Test
    void refuseUneEntrepriseNonValidee() {
        UUID profilId = UUID.randomUUID();
        StudentProfileEntity p = profil(profilId, UUID.randomUUID());
        when(students.findById(profilId)).thenReturn(Optional.of(p));
        CompanyEntity nonValidee = entreprise(false);
        when(companies.findById(companyId)).thenReturn(Optional.of(nonValidee));

        ApiException e = assertThrows(ApiException.class,
                () -> service.recommander(UUID.randomUUID(), profilId, companyId, "ok"));

        assertEquals("COMPANY_NOT_VALIDATED", e.getCode());
        verify(repository, never()).save(any());
    }

    @Test
    void lEntrepriseLitSesRecommandationsAvecLesNoms() {
        UUID profilId = UUID.randomUUID();
        UUID alumniCompte = UUID.randomUUID();
        StudentProfileEntity p = profil(profilId, UUID.randomUUID());
        Recommendation reco = new Recommendation(alumniCompte, profilId, companyId, "À rencontrer");
        when(repository.findByCompanyIdOrderByCreatedAtDesc(companyId)).thenReturn(List.of(reco));
        when(students.findAllById(any())).thenReturn(List.of(p));
        Alumni a = mock(Alumni.class);
        when(a.getUserId()).thenReturn(alumniCompte);
        when(a.getFirstName()).thenReturn("Ernest");
        when(a.getLastName()).thenReturn("Diatta");
        when(alumni.findByUserIdIn(any())).thenReturn(List.of(a));

        List<ReceivedRecommendation> recues = service.receivedBy(
                new AuthenticatedUser(gestionnaire, "rh@teranga.sn", "ENTREPRISE", companyId));

        assertEquals(1, recues.size());
        assertEquals("Awa Diop", recues.get(0).getStudentName());
        assertEquals("Ernest Diatta", recues.get(0).getRecommenderName());
        assertEquals("À rencontrer", recues.get(0).getComments());
    }

    @Test
    void sansFicheLaListeEstVide() {
        UUID compte = UUID.randomUUID();
        when(companies.findFirstByOwnerIdOrderByCreatedAtAsc(compte)).thenReturn(Optional.empty());

        assertTrue(service.receivedBy(new AuthenticatedUser(compte, "x@y.sn", "ENTREPRISE")).isEmpty());
    }

    @Test
    void unAutreRoleNeLitPasLesRecommandationsRecues() {
        ApiException e = assertThrows(ApiException.class,
                () -> service.receivedBy(new AuthenticatedUser(UUID.randomUUID(), "a@b.sn", "ALUMNI")));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void lNotifierPrevientLEtudiantPuisLEntreprise() {
        NotificationClient client = mock(NotificationClient.class);
        UUID etudiant = UUID.randomUUID();
        UUID reco = UUID.randomUUID();

        new RecommendationNotifier(client).onCreated(new RecommendationCreated(reco, etudiant, gestionnaire));

        ArgumentCaptor<SendNotificationRequest> sent = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(client, times(2)).send(sent.capture());
        assertEquals(etudiant, sent.getAllValues().get(0).getUserId());
        assertEquals(gestionnaire, sent.getAllValues().get(1).getUserId());
        assertEquals(NotificationType.SYSTEM_ALERT, sent.getValue().getType());
        assertEquals(reco.toString(), sent.getValue().getReferenceId());
    }

    @Test
    void lEchecDeNotificationNeRemontePas() {
        NotificationClient client = mock(NotificationClient.class);
        org.mockito.Mockito.doThrow(new RuntimeException("down")).when(client).send(any());

        new RecommendationNotifier(client).onCreated(new RecommendationCreated(UUID.randomUUID(), UUID.randomUUID(), null));
    }
}
