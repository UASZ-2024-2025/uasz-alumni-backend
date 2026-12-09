package com.uasz.alumni.alumnistudentcompany.service;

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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecommendationService {

    private final RecommendationRepository repository;
    private final StudentProfileRepository students;
    private final CompanyRepository companies;
    private final AlumniRepository alumni;
    private final ApplicationEventPublisher events;

    public RecommendationService(RecommendationRepository repository, StudentProfileRepository students,
                                 CompanyRepository companies, AlumniRepository alumni,
                                 ApplicationEventPublisher events) {
        this.repository = repository;
        this.students = students;
        this.companies = companies;
        this.alumni = alumni;
        this.events = events;
    }

    /**
     * Enregistre la recommandation ; l'étudiant et le gestionnaire de la fiche entreprise sont notifiés après le
     * commit (voir RecommendationNotifier). {@code studentId} : identifiant du profil étudiant (celui de l'annuaire)
     * ou de son compte. La notification vise toujours le compte, seul identifiant connu du service de notification.
     */
    @Transactional
    public Recommendation recommander(UUID recommenderId, UUID studentId, UUID companyId, String comments) {
        StudentProfileEntity student = students.findById(studentId)
                .or(() -> students.findByUserId(studentId))
                .filter(profile -> !profile.isAlumniAccount())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "STUDENT_NOT_FOUND",
                        "Profil étudiant introuvable : " + studentId));
        CompanyEntity company = companies.findById(companyId)
                .filter(CompanyEntity::isPartner)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "COMPANY_NOT_VALIDATED",
                        "On ne recommande un étudiant qu'auprès d'une entreprise validée"));
        Recommendation saved = repository.save(
                new Recommendation(recommenderId, student.getId(), company.getId(), comments));
        events.publishEvent(new RecommendationCreated(saved.getId(), student.getUserId(), company.getOwnerId()));
        return saved;
    }

    /** Recommandations reçues par la fiche du compte ENTREPRISE connecté (liste vide sans fiche). */
    @Transactional(readOnly = true)
    public List<ReceivedRecommendation> receivedBy(AuthenticatedUser caller) {
        if (!StudentReadAccess.COMPANY.equals(caller.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul un compte entreprise consulte les recommandations reçues");
        }
        Optional<CompanyEntity> company = caller.companyId() != null
                ? companies.findById(caller.companyId())
                : companies.findFirstByOwnerIdOrderByCreatedAtAsc(caller.id());
        if (company.isEmpty()) {
            return List.of();
        }
        List<Recommendation> received = repository.findByCompanyIdOrderByCreatedAtDesc(company.get().getId());
        Map<UUID, StudentProfileEntity> studentsById = students.findAllById(
                received.stream().map(Recommendation::getStudentId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(StudentProfileEntity::getId, Function.identity()));
        Map<UUID, Alumni> recommenders = alumni.findByUserIdIn(
                received.stream().map(Recommendation::getRecommenderId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Alumni::getUserId, Function.identity()));
        return received.stream().map(r -> {
            StudentProfileEntity s = studentsById.get(r.getStudentId());
            Alumni a = recommenders.get(r.getRecommenderId());
            return new ReceivedRecommendation()
                    .id(r.getId())
                    .studentId(r.getStudentId())
                    .studentName(s == null ? null : fullName(s.getFirstName(), s.getLastName()))
                    .studentSpecialty(s == null ? null : s.getSpecialty())
                    .recommenderId(r.getRecommenderId())
                    .recommenderName(a == null ? null : fullName(a.getFirstName(), a.getLastName()))
                    .comments(r.getComments())
                    .createdAt(r.getCreatedAt());
        }).toList();
    }

    private static String fullName(String first, String last) {
        String name = ((first == null ? "" : first) + " " + (last == null ? "" : last)).trim();
        return name.isEmpty() ? null : name;
    }
}
