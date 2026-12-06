package com.uasz.alumni.alumnistudentcompany.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Recommendation;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.RecommendationRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.notificationmessaging.spi.model.NotificationType;
import com.uasz.alumni.notificationmessaging.spi.model.SendNotificationRequest;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class RecommendationServiceTest {

    private final RecommendationRepository repository = mock(RecommendationRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final StudentProfileRepository students = mock(StudentProfileRepository.class);
    private final RecommendationService service = new RecommendationService(repository, students, events);

    private StudentProfileEntity profil(UUID id, UUID userId) {
        StudentProfileEntity p = mock(StudentProfileEntity.class);
        when(p.getId()).thenReturn(id);
        when(p.getUserId()).thenReturn(userId);
        return p;
    }

    @Test
    void notifieLeCompteDeLEtudiantQuandOnEnvoieLIdDuProfil() {
        when(repository.save(any(Recommendation.class))).thenAnswer(i -> i.getArgument(0));
        UUID alumni = UUID.randomUUID();
        UUID profilId = UUID.randomUUID();
        UUID compte = UUID.randomUUID();
        StudentProfileEntity p = profil(profilId, compte);
        when(students.findById(profilId)).thenReturn(Optional.of(p));

        Recommendation r = service.recommander(alumni, profilId, UUID.randomUUID(), "Très bon profil");

        assertEquals(alumni, r.getRecommenderId());
        assertEquals(profilId, r.getStudentId());
        verify(events).publishEvent(new RecommendationCreated(r.getId(), compte));
    }

    @Test
    void accepteAussiLIdDuCompte() {
        when(repository.save(any(Recommendation.class))).thenAnswer(i -> i.getArgument(0));
        UUID profilId = UUID.randomUUID();
        UUID compte = UUID.randomUUID();
        StudentProfileEntity p = profil(profilId, compte);
        when(students.findById(compte)).thenReturn(Optional.empty());
        when(students.findByUserId(compte)).thenReturn(Optional.of(p));

        Recommendation r = service.recommander(UUID.randomUUID(), compte, UUID.randomUUID(), "ok");

        assertEquals(profilId, r.getStudentId());
        verify(events).publishEvent(new RecommendationCreated(r.getId(), compte));
    }

    @Test
    void refuseUnEtudiantInconnu() {
        UUID inconnu = UUID.randomUUID();
        when(students.findById(inconnu)).thenReturn(Optional.empty());
        when(students.findByUserId(inconnu)).thenReturn(Optional.empty());

        ApiException e = assertThrows(ApiException.class,
                () -> service.recommander(UUID.randomUUID(), inconnu, UUID.randomUUID(), "ok"));

        assertEquals("STUDENT_NOT_FOUND", e.getCode());
        verify(repository, never()).save(any());
    }

    @Test
    void lNotifierEnvoieUneNotificationInAppALEtudiant() {
        NotificationClient client = mock(NotificationClient.class);
        UUID etudiant = UUID.randomUUID();
        UUID reco = UUID.randomUUID();

        new RecommendationNotifier(client).onCreated(new RecommendationCreated(reco, etudiant));

        ArgumentCaptor<SendNotificationRequest> sent = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(client).send(sent.capture());
        assertEquals(etudiant, sent.getValue().getUserId());
        assertEquals(NotificationType.SYSTEM_ALERT, sent.getValue().getType());
        assertEquals(reco.toString(), sent.getValue().getReferenceId());
    }

    @Test
    void lEchecDeNotificationNeRemontePas() {
        NotificationClient client = mock(NotificationClient.class);
        org.mockito.Mockito.doThrow(new RuntimeException("down")).when(client).send(any());

        new RecommendationNotifier(client).onCreated(new RecommendationCreated(UUID.randomUUID(), UUID.randomUUID()));
    }
}
