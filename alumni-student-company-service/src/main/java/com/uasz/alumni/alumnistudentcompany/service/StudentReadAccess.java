package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.CompanyEntity;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.CompanyRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Qui peut lire les données d'un étudiant (ALUM-271).
 *
 * <ul>
 *   <li>CV, PDF et photo : l'étudiant lui-même, l'administrateur, les enseignants, les Alumni (qui recommandent)
 *       et les entreprises dont la fiche est validée (qui recrutent). Pas les autres étudiants.</li>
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

    public boolean canReadCv(StudentProfileEntity student, AuthenticatedUser user) {
        if (user.id() != null && user.id().equals(student.getUserId())) {
            return true;
        }
        if (CV_READER_ROLES.contains(user.role())) {
            return true;
        }
        return COMPANY.equals(user.role()) && hasValidatedCompany(user);
    }

    public void requireCvReader(StudentProfileEntity student, AuthenticatedUser user) {
        if (!canReadCv(student, user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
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
