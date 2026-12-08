package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.CompanyEntity;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.CompanyRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Qui peut lire les données d'un étudiant (ALUM-271).
 *
 * <ul>
 *   <li>CV, PDF et photo : l'étudiant lui-même, l'administrateur, les enseignants, les Alumni (qui recommandent)
 *       et les entreprises dont la fiche est validée (qui recrutent). Pas les autres étudiants.</li>
 *   <li>Un CV caché par son auteur (ALUM-275) n'est plus lu que par lui et l'administrateur : 404 pour les autres.</li>
 *   <li>Annuaire des étudiants : tout compte connecté, sauf une entreprise dont la fiche n'est pas encore validée.</li>
 * </ul>
 */
@Component
public class StudentReadAccess {

    static final String ADMIN = "ADMINISTRATEUR";
    static final String COMPANY = "ENTREPRISE";
    private static final Set<String> CV_READER_ROLES = Set.of(ADMIN, "ENSEIGNANT", "ALUMNI");

    private final CompanyRepository companies;

    public StudentReadAccess(CompanyRepository companies) {
        this.companies = companies;
    }

    /** Résultat du contrôle de lecture d'un CV. */
    public enum CvAccess { ALLOWED, HIDDEN, FORBIDDEN }

    public CvAccess cvAccess(StudentProfileEntity student, AuthenticatedUser user) {
        return cvAccess(student.getUserId(), student.isCvHidden(), user);
    }

    /** Même règle pour un CV importé (ALUM-273), d'après le compte de son auteur. */
    public CvAccess cvAccess(UUID ownerUserId, boolean hidden, AuthenticatedUser user) {
        boolean owner = user.id() != null && user.id().equals(ownerUserId);
        if (owner || ADMIN.equals(user.role())) {
            return CvAccess.ALLOWED;
        }
        boolean reader = CV_READER_ROLES.contains(user.role())
                || (COMPANY.equals(user.role()) && hasValidatedCompany(user));
        if (!reader) {
            return CvAccess.FORBIDDEN;
        }
        // « Je suis inséré » (ALUM-275) : le CV disparaît pour les autres
        return hidden ? CvAccess.HIDDEN : CvAccess.ALLOWED;
    }

    public boolean canReadCv(StudentProfileEntity student, AuthenticatedUser user) {
        return cvAccess(student, user) == CvAccess.ALLOWED;
    }

    public void requireCvReader(StudentProfileEntity student, AuthenticatedUser user) {
        require(cvAccess(student, user));
    }

    public void require(CvAccess access) {
        switch (access) {
            case ALLOWED -> { }
            case HIDDEN -> throw new ApiException(HttpStatus.NOT_FOUND, "CV_HIDDEN",
                    "Ce CV n'est plus consultable : son auteur l'a désactivé");
            case FORBIDDEN -> throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Le CV d'un étudiant est réservé à l'étudiant, à l'équipe pédagogique, aux Alumni et aux entreprises validées");
        }
    }

    /** Annuaire : 403 pour une entreprise tant que sa fiche n'est pas validée par l'administration. */
    public void requireDirectoryReader(AuthenticatedUser user) {
        if (COMPANY.equals(user.role()) && !hasValidatedCompany(user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "COMPANY_NOT_VALIDATED",
                    "L'annuaire des étudiants s'ouvre une fois votre fiche entreprise validée par l'administration");
        }
    }

    /** Fiche du compte : celle du jeton ({@code companyId}), sinon celle dont il est le gestionnaire. */
    private boolean hasValidatedCompany(AuthenticatedUser user) {
        Optional<CompanyEntity> company = user.companyId() != null
                ? companies.findById(user.companyId())
                : companies.findFirstByOwnerIdOrderByCreatedAtAsc(user.id());
        return company.map(CompanyEntity::isPartner).orElse(false);
    }
}
