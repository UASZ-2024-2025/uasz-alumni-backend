package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.model.PromotionEntity;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.repository.PromotionRepository;
import com.uasz.alumni.alumnistudentcompany.spi.model.Promotion;
import com.uasz.alumni.alumnistudentcompany.spi.model.PromotionCreateRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.StudentProfile;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Promotions académiques (ALUM-88). Les diplômés d'une promotion sont les Alumni dont l'année de diplôme et la
 * spécialité (sans tenir compte de la casse) sont celles de la promotion : {@code graduateCount} est calculé
 * avec la même règle que la liste, les deux correspondent donc toujours.
 */
@Service
public class PromotionService {

    static final int MIN_YEAR = 1990;
    static final int MAX_YEAR = 2100;
    static final int SPECIALTY_MAX = 150;

    private final PromotionRepository promotions;
    private final AlumniRepository alumni;

    private final ProfileAccess access;

    public PromotionService(PromotionRepository promotions, AlumniRepository alumni, ProfileAccess access) {
        this.promotions = promotions;
        this.alumni = alumni;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<Promotion> list() {
        return promotions.findAllByOrderByAcademicYearDescSpecialtyAsc().stream().map(this::toDto).toList();
    }

    @Transactional
    public Promotion create(PromotionCreateRequest request) {
        Integer year = request.getAcademicYear();
        String specialty = validSpecialty(request);
        validateYear(year);
        if (promotions.existsByAcademicYearAndSpecialtyIgnoreCase(year, specialty)) {
            throw duplicate(year, specialty);
        }
        try {
            return toDto(promotions.saveAndFlush(new PromotionEntity(year, specialty)));
        } catch (DataIntegrityViolationException e) {
            // deux créations simultanées : l'index unique (année, spécialité) tranche
            throw duplicate(year, specialty);
        }
    }

    /** Mêmes règles que la création ; garder la même année et la même spécialité n'est pas un doublon. */
    @Transactional
    public Promotion update(UUID promotionId, PromotionCreateRequest request) {
        PromotionEntity promotion = find(promotionId);
        Integer year = request.getAcademicYear();
        String specialty = validSpecialty(request);
        validateYear(year);
        boolean same = year.equals(promotion.getAcademicYear()) && specialty.equalsIgnoreCase(promotion.getSpecialty());
        if (!same && promotions.existsByAcademicYearAndSpecialtyIgnoreCase(year, specialty)) {
            throw duplicate(year, specialty);
        }
        promotion.update(year, specialty);
        try {
            return toDto(promotions.saveAndFlush(promotion));
        } catch (DataIntegrityViolationException e) {
            throw duplicate(year, specialty);
        }
    }

    /** Les Alumni ne sont pas touchés : seule la promotion disparaît de la liste. */
    @Transactional
    public void delete(UUID promotionId) {
        promotions.delete(find(promotionId));
    }

    private PromotionEntity find(UUID promotionId) {
        return promotions.findById(promotionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PROMOTION_NOT_FOUND", "Promotion introuvable."));
    }

    private static void validateYear(Integer year) {
        if (year == null || year < MIN_YEAR || year > MAX_YEAR) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ACADEMIC_YEAR",
                    "L'année académique doit être comprise entre " + MIN_YEAR + " et " + MAX_YEAR + ".");
        }
    }

    private static String validSpecialty(PromotionCreateRequest request) {
        String specialty = request.getSpecialty() == null ? "" : request.getSpecialty().trim();
        if (specialty.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SPECIALTY", "La spécialité est obligatoire.");
        }
        if (specialty.length() > SPECIALTY_MAX) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SPECIALTY",
                    "La spécialité ne doit pas dépasser " + SPECIALTY_MAX + " caractères.");
        }
        return specialty;
    }

    @Transactional(readOnly = true)
    public List<StudentProfile> graduates(UUID promotionId) {
        PromotionEntity promotion = find(promotionId);
        return visibleGraduates(promotion).stream().map(this::toGraduate).toList();
    }

    /** Liste et compteur suivent la visibilité des profils (ALUM-323). */
    private List<Alumni> visibleGraduates(PromotionEntity promotion) {
        return alumni.findByGraduationYearAndSpecialtyIgnoreCaseOrderByLastNameAscFirstNameAsc(
                        promotion.getAcademicYear(), promotion.getSpecialty())
                .stream().filter(a -> a.isProfileVisible() || access.seesAll(a)).toList();
    }

    private Promotion toDto(PromotionEntity p) {
        return new Promotion()
                .id(p.getId())
                .academicYear(p.getAcademicYear())
                .specialty(p.getSpecialty())
                .graduateCount(visibleGraduates(p).size());
    }

    private StudentProfile toGraduate(Alumni a) {
        return new StudentProfile()
                .id(a.getId())
                .userId(a.getUserId())
                .firstName(a.getFirstName())
                .lastName(a.getLastName())
                .email(access.showsContact(a) ? a.getEmail() : null)
                .specialty(a.getSpecialty())
                .academicYear(a.getGraduationYear());
    }

    private static ApiException duplicate(Integer year, String specialty) {
        return new ApiException(HttpStatus.CONFLICT, "PROMOTION_ALREADY_EXISTS",
                "La promotion " + specialty + " " + year + " existe déjà.");
    }
}
