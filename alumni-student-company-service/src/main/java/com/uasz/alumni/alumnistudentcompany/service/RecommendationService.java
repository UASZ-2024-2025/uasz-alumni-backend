package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Recommendation;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.RecommendationRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecommendationService {

    private final RecommendationRepository repository;
    private final StudentProfileRepository students;
    private final ApplicationEventPublisher events;

    public RecommendationService(RecommendationRepository repository, StudentProfileRepository students,
                                 ApplicationEventPublisher events) {
        this.repository = repository;
        this.students = students;
        this.events = events;
    }

    /**
     * Enregistre la recommandation ; l'étudiant est notifié après le commit (voir RecommendationNotifier).
     * {@code studentId} : identifiant du profil étudiant (celui de l'annuaire) ou de son compte. La notification
     * vise toujours le compte, seul identifiant connu du service de notification.
     */
    @Transactional
    public Recommendation recommander(UUID recommenderId, UUID studentId, UUID companyId, String comments) {
        StudentProfileEntity student = students.findById(studentId)
                .or(() -> students.findByUserId(studentId))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "STUDENT_NOT_FOUND",
                        "Profil étudiant introuvable : " + studentId));
        Recommendation saved = repository.save(
                new Recommendation(recommenderId, student.getId(), companyId, comments));
        events.publishEvent(new RecommendationCreated(saved.getId(), student.getUserId()));
        return saved;
    }
}
