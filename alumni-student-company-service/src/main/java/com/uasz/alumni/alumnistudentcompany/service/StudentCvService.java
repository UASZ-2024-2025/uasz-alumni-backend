package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.StudentCvEntity;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.StudentCvRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.security.CurrentUserProvider;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvEducation;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvExperience;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvLanguage;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CV de l'étudiant (ALUM-109), en deux versions au plus : une française et une anglaise (ALUM-272), chacune avec
 * son modèle. {@code id} est l'identifiant du profil étudiant ou celui de son compte (le front ne connaît que le
 * second) ; un Alumni a aussi un CV (ALUM-273, voir {@link CvHolders}). Lecture : voir {@link StudentReadAccess}.
 * Écriture : l'auteur ou un administrateur ; un PUT remplace toute la version de sa langue, sans toucher à l'autre.
 * {@code hasPhoto} indique si l'appelant peut afficher la photo du CV (ALUM-255, voir StudentCvPhotoService).
 */
@Service
public class StudentCvService {

    static final int MAX_SKILLS = 50;
    static final int MAX_SECTION_ITEMS = 20;
    private static final String ROLE_ADMIN = "ADMINISTRATEUR";
    static final String FRENCH = "Français";
    static final String ENGLISH = "Anglais";
    /** Modèles proposés par l'éditeur (et gérés par le PDF), propres à chaque langue (ALUM-272). */
    static final Map<String, List<String>> TEMPLATES = Map.of(
            FRENCH, List.of("MODERN_BLUE", "UASZ_VERT", "CLASSIC"),
            ENGLISH, List.of("RESUME_CLASSIC", "RESUME_MODERN"));
    static final List<String> LANGUAGES = List.of(FRENCH, ENGLISH);
    private static final LocalDate OLDEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

    private final StudentCvRepository cvs;
    private final CurrentUserProvider currentUserProvider;
    private final StudentCvPhotoService photos;
    private final StudentReadAccess readAccess;
    private final CvHolders holders;
    private final CvPdfRenderer renderer;

    public StudentCvService(StudentCvRepository cvs, CurrentUserProvider currentUserProvider,
            StudentCvPhotoService photos, StudentReadAccess readAccess, CvHolders holders, CvPdfRenderer renderer) {
        this.cvs = cvs;
        this.currentUserProvider = currentUserProvider;
        this.photos = photos;
        this.readAccess = readAccess;
        this.holders = holders;
        this.renderer = renderer;
    }

    /**
     * Lecture d'une version du CV (et du PDF, qui passe par ici) : voir {@link StudentReadAccess}.
     * {@code language} absent : la version française, sinon l'anglaise.
     */
    @Transactional(readOnly = true)
    public CvResponse get(UUID id, String language) {
        StudentProfileEntity student = holders.find(id);
        AuthenticatedUser user = currentUserProvider.require();
        readAccess.requireCvReader(student, user);
        StudentCvEntity cv = (language == null ? preferred(student) : version(student, checkLanguage(language)))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CV_NOT_FOUND",
                        "Cet étudiant n'a pas encore de CV" + (language == null ? "" : " en " + language)));
        return present(cv, student, user);
    }

    /** Les deux versions (française puis anglaise) ; liste vide pour un lecteur à qui le CV est caché. */
    @Transactional(readOnly = true)
    public List<CvResponse> list(UUID id) {
        StudentProfileEntity student = holders.find(id);
        AuthenticatedUser user = currentUserProvider.require();
        StudentReadAccess.CvAccess access = readAccess.cvAccess(student, user);
        if (access == StudentReadAccess.CvAccess.HIDDEN) {
            return List.of();
        }
        readAccess.requireCvReader(student, user);
        return cvs.findByStudentId(student.getId()).stream()
                .sorted(Comparator.comparingInt(cv -> LANGUAGES.indexOf(cv.getLanguage())))
                .map(cv -> present(cv, student, user))
                .toList();
    }

    @Transactional
    public CvResponse update(UUID id, CvRequest request) {
        StudentProfileEntity student = holders.find(id);
        AuthenticatedUser user = currentUserProvider.require();
        if (!ROLE_ADMIN.equals(user.role()) && !user.id().equals(student.getUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul l'étudiant concerné ou un administrateur peut modifier ce CV");
        }

        String language = oneOf("language", required("language", request.getLanguage(), 50), LANGUAGES);
        StudentCvEntity cv = version(student, language)
                .orElseGet(() -> new StudentCvEntity(student.getId(), language));
        cv.setTitle(required("title", request.getTitle(), 150));
        cv.setTemplate(oneOf("template", required("template", request.getTemplate(), 50), TEMPLATES.get(language)));
        // absent : on garde le choix déjà enregistré (affiché par défaut)
        if (request.getShowPhone() != null) {
            cv.setShowPhone(request.getShowPhone());
        }
        cv.setSummary(optional("summary", request.getSummary(), 4000));
        // âge, nationalité et permis : jamais dans un CV anglais
        if (FRENCH.equals(language)) {
            cv.setPersonalDetails(birthDate(request.getBirthDate()),
                    optional("nationality", request.getNationality(), 80),
                    optional("drivingLicence", request.getDrivingLicence(), 50));
        } else {
            cv.setPersonalDetails(null, null, null);
        }
        cv.replaceSections(
                skills(request.getSkills()),
                section("experiences", request.getExperiences(), StudentCvService::experience),
                section("educations", request.getEducations(), StudentCvService::education),
                section("languages", request.getLanguages(), StudentCvService::language));
        return present(cvs.save(cv), student, user);
    }

    /** Lecture : la version française d'abord (CV d'avant ALUM-272), sinon l'anglaise. */
    private Optional<StudentCvEntity> preferred(StudentProfileEntity student) {
        return version(student, FRENCH).or(() -> version(student, ENGLISH));
    }

    private Optional<StudentCvEntity> version(StudentProfileEntity student, String language) {
        return cvs.findByStudentIdAndLanguage(student.getId(), language);
    }

    private CvResponse present(StudentCvEntity entity, StudentProfileEntity student, AuthenticatedUser user) {
        CvResponse cv = toDto(entity);
        return cv.hasPhoto(FRENCH.equals(entity.getLanguage()) && photos.visibleTo(student, user))
                .onePage(renderer.fitsOnePage(cv, student, entity.isShowPhone()));
    }

    private static String checkLanguage(String language) {
        return oneOf("language", language, LANGUAGES);
    }

    private static LocalDate birthDate(LocalDate value) {
        if (value != null && (value.isAfter(LocalDate.now()) || value.isBefore(OLDEST_BIRTH_DATE))) {
            throw badRequest("birthDate : date de naissance invalide");
        }
        return value;
    }

    // ---------- validation ----------

    private static String required(String field, String value, int max) {
        String cleaned = optional(field, value, max);
        if (cleaned == null) {
            throw badRequest(field + " est obligatoire");
        }
        return cleaned;
    }

    private static String optional(String field, String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw badRequest(field + " : " + max + " caractères maximum");
        }
        return trimmed;
    }

    private static String oneOf(String field, String value, List<String> allowed) {
        if (!allowed.contains(value)) {
            throw badRequest(field + " doit valoir " + String.join(", ", allowed));
        }
        return value;
    }

    /** Trim, vides et doublons (insensibles à la casse) retirés, ordre conservé. */
    private static List<String> skills(List<String> values) {
        List<String> cleaned = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String value : values == null ? List.<String>of() : values) {
            String skill = optional("skills", value, 100);
            if (skill != null && seen.add(skill.toLowerCase(Locale.ROOT))) {
                cleaned.add(skill);
            }
        }
        if (cleaned.size() > MAX_SKILLS) {
            throw badRequest("skills : " + MAX_SKILLS + " éléments maximum");
        }
        return cleaned;
    }

    /** Entrées entièrement vides ignorées (ligne ajoutée puis laissée vide dans le formulaire). */
    private static <I, O> List<O> section(String field, List<I> values, Function<I, O> mapper) {
        List<O> items = (values == null ? List.<I>of() : values).stream()
                .filter(Objects::nonNull).map(mapper).filter(Objects::nonNull).toList();
        if (items.size() > MAX_SECTION_ITEMS) {
            throw badRequest(field + " : " + MAX_SECTION_ITEMS + " éléments maximum");
        }
        return items;
    }

    private static StudentCvEntity.Experience experience(CvExperience e) {
        String company = optional("experiences.companyName", e.getCompanyName(), 150);
        String position = optional("experiences.position", e.getPosition(), 150);
        String description = optional("experiences.description", e.getDescription(), 2000);
        if (company == null && position == null && description == null
                && e.getStartDate() == null && e.getEndDate() == null) {
            return null;
        }
        if (company == null || position == null) {
            throw badRequest("experiences : l'entreprise et le poste sont obligatoires");
        }
        if (e.getStartDate() != null && e.getStartDate().isAfter(LocalDate.now())) {
            throw badRequest("experiences : une expérience ne peut pas commencer dans le futur");
        }
        checkDates("experiences", e.getStartDate(), e.getEndDate());
        return new StudentCvEntity.Experience(company, position, e.getStartDate(), e.getEndDate(), description);
    }

    private static StudentCvEntity.Education education(CvEducation e) {
        String institution = optional("educations.institution", e.getInstitution(), 200);
        String degree = optional("educations.degree", e.getDegree(), 150);
        String field = optional("educations.fieldOfStudy", e.getFieldOfStudy(), 150);
        if (institution == null && degree == null && field == null
                && e.getStartDate() == null && e.getEndDate() == null) {
            return null;
        }
        checkDates("educations", e.getStartDate(), e.getEndDate());
        return new StudentCvEntity.Education(institution, degree, field, e.getStartDate(), e.getEndDate());
    }

    private static StudentCvEntity.Language language(CvLanguage l) {
        String language = optional("languages.language", l.getLanguage(), 50);
        String proficiency = optional("languages.proficiency", l.getProficiency(), 50);
        return language == null ? null : new StudentCvEntity.Language(language, proficiency);
    }

    private static void checkDates(String field, LocalDate start, LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw badRequest(field + " : la date de fin précède la date de début");
        }
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    // ---------- mapping ----------

    /** Chemin du PDF, relatif à l'URL de base de l'API. Le PDF est généré à la demande : il est toujours à jour. */
    private static String pdfPath(UUID studentId, String language) {
        return "/students/" + studentId + "/cv/pdf?language="
                + URLEncoder.encode(ENGLISH.equals(language) ? ENGLISH : FRENCH, StandardCharsets.UTF_8);
    }

    static CvResponse toDto(StudentCvEntity cv) {
        return new CvResponse()
                .id(cv.getId())
                .studentId(cv.getStudentId())
                .title(cv.getTitle())
                .template(cv.getTemplate())
                .language(cv.getLanguage())
                .showPhone(cv.isShowPhone())
                .birthDate(cv.getBirthDate())
                .nationality(cv.getNationality())
                .drivingLicence(cv.getDrivingLicence())
                .summary(cv.getSummary())
                .fileUrl(pdfPath(cv.getStudentId(), cv.getLanguage()))
                .skills(new ArrayList<>(cv.getSkills()))
                .experiences(cv.getExperiences().stream().map(e -> new CvExperience()
                        .companyName(e.getCompanyName()).position(e.getPosition())
                        .startDate(e.getStartDate()).endDate(e.getEndDate()).description(e.getDescription()))
                        .toList())
                .educations(cv.getEducations().stream().map(e -> new CvEducation()
                        .institution(e.getInstitution()).degree(e.getDegree()).fieldOfStudy(e.getFieldOfStudy())
                        .startDate(e.getStartDate()).endDate(e.getEndDate()))
                        .toList())
                .languages(cv.getLanguages().stream().map(l -> new CvLanguage()
                        .language(l.getLanguage()).proficiency(l.getProficiency()))
                        .toList());
    }
}
