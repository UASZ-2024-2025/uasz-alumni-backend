package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.model.Experience;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.repository.ExperienceRepository;
import com.uasz.alumni.alumnistudentcompany.spi.model.WorkExperienceRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Parcours professionnel des Alumni.
 * Règle : au plus une expérience courante (isCurrent) par Alumni ; elle alimente
 * currentCompany / currentPosition du profil (données reprises par analytics-matching-service
 * pour le taux d'insertion).
 */
@Service
public class AlumniExperienceService {

    private final AlumniRepository alumniRepository;
    private final ExperienceRepository experienceRepository;

    private final ProfileAccess access;

    public AlumniExperienceService(AlumniRepository alumniRepository, ExperienceRepository experienceRepository,
                                   ProfileAccess access) {
        this.access = access;
        this.alumniRepository = alumniRepository;
        this.experienceRepository = experienceRepository;
    }

    @Transactional(readOnly = true)
    public List<Experience> listExperiences(UUID id) {
        Alumni alumni = access.readable(id);
        return access.showsProfessional(alumni)
                ? experienceRepository.findByAlumniIdOrderByStartDateDesc(alumni.getId())
                : List.of();
    }

    /**
     * Ajoute une expérience au parcours de l'Alumni appelant (un Alumni n'ajoute que ses propres expériences).
     *
     * @param callerUserId identifiant du compte appelant (claim "sub" du JWT)
     */
    @Transactional
    public Experience addExperience(UUID id, WorkExperienceRequest request, UUID callerUserId) {
        Alumni alumni = lockOwnedAlumni(id, callerUserId);
        boolean current = Boolean.TRUE.equals(request.getIsCurrent());
        validateDates(request, current);

        if (current) {
            unmarkOtherCurrent(alumni.getId(), null);
            alumni.updateCurrentJob(request.getCompanyName(), request.getPosition());
        }
        Experience experience = new Experience(alumni.getId(), request.getCompanyName(),
                request.getPosition(), request.getStartDate(), request.getEndDate(), current, request.getDescription());
        detail(experience, request);
        return experienceRepository.save(experience);
    }

    /**
     * Modifie une expérience de l'Alumni appelant (ALUM-271) : c'est ainsi qu'il déclare la fin d'un emploi
     * ({@code isCurrent} = false et une date de fin). Le poste actuel du profil suit l'expérience courante.
     */
    @Transactional
    public Experience updateExperience(UUID id, UUID experienceId, WorkExperienceRequest request, UUID callerUserId) {
        Alumni alumni = lockOwnedAlumni(id, callerUserId);
        Experience experience = findExperience(alumni.getId(), experienceId);
        boolean current = Boolean.TRUE.equals(request.getIsCurrent());
        validateDates(request, current);

        boolean wasCurrent = experience.isCurrent();
        if (current) {
            unmarkOtherCurrent(alumni.getId(), experienceId);
        }
        experience.update(request.getCompanyName(), request.getPosition(), request.getStartDate(),
                request.getEndDate(), current, request.getDescription());
        detail(experience, request);
        if (current) {
            alumni.updateCurrentJob(request.getCompanyName(), request.getPosition());
        } else if (wasCurrent) {
            // fin de l'emploi actuel : l'Alumni n'a plus de poste déclaré
            alumni.updateCurrentJob(null, null);
        }
        return experience;
    }

    @Transactional
    public void deleteExperience(UUID id, UUID experienceId, UUID callerUserId) {
        Alumni alumni = lockOwnedAlumni(id, callerUserId);
        Experience experience = findExperience(alumni.getId(), experienceId);
        experienceRepository.delete(experience);
        if (experience.isCurrent()) {
            alumni.updateCurrentJob(null, null);
        }
    }

    private static void detail(Experience experience, WorkExperienceRequest request) {
        experience.detail(request.getEmploymentType() == null ? null : request.getEmploymentType().getValue(),
                ProfileInput.text("location", request.getLocation(), 150), ProfileInput.tags(request.getSkills()));
    }

    private Alumni lockOwnedAlumni(UUID id, UUID callerUserId) {
        UUID alumniId = resolveAlumniId(id);
        Alumni alumni = alumniRepository.findByIdForUpdate(alumniId).orElseThrow(() -> alumniNotFound(alumniId));
        if (!alumni.getUserId().equals(callerUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul le propriétaire du profil peut modifier son parcours");
        }
        return alumni;
    }

    private Experience findExperience(UUID alumniId, UUID experienceId) {
        return experienceRepository.findByIdAndAlumniId(experienceId, alumniId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "EXPERIENCE_NOT_FOUND", "Expérience introuvable : " + experienceId));
    }

    /**
     * Une seule isCurrent = true à la fois : l'ancienne expérience courante ne l'est plus. Hibernate exécute les
     * INSERT avant les UPDATE au flush : on force les UPDATE d'abord, sinon l'index unique
     * uq_work_experiences_one_current serait violé.
     */
    private void unmarkOtherCurrent(UUID alumniId, UUID keptId) {
        experienceRepository.findByAlumniIdAndCurrentTrue(alumniId).stream()
                .filter(e -> !e.getId().equals(keptId))
                .forEach(Experience::unmarkCurrent);
        experienceRepository.flush();
    }

    private static void validateDates(WorkExperienceRequest request, boolean current) {
        if (current && request.getEndDate() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EXPERIENCE",
                    "Une expérience courante ne peut pas avoir de date de fin");
        }
        if (request.getEndDate() != null && request.getEndDate().isBefore(request.getStartDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EXPERIENCE",
                    "La date de fin doit être postérieure ou égale à la date de début");
        }
    }

    /** Identifiant du profil, que {@code id} soit celui du profil ou celui du compte (« Mon profil » du front). */
    private UUID resolveAlumniId(UUID id) {
        if (alumniRepository.existsById(id)) {
            return id;
        }
        return alumniRepository.findByUserId(id).map(Alumni::getId).orElseThrow(() -> alumniNotFound(id));
    }

    private static ApiException alumniNotFound(UUID alumniId) {
        return new ApiException(HttpStatus.NOT_FOUND, "ALUMNI_NOT_FOUND", "Alumni introuvable : " + alumniId);
    }
}
