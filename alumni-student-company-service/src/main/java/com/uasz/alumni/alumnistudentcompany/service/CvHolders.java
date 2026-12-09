package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.security.CurrentUserProvider;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Profil qui porte un CV (étudiant, ou Alumni depuis ALUM-273). {@code id} est l'identifiant du profil ou celui du
 * compte. Un Alumni n'a pas de profil étudiant : le sien est créé à sa première demande sur son propre CV, dans une
 * transaction à part (les lectures du CV sont en lecture seule).
 */
@Component
public class CvHolders {

    static final String ALUMNI = "ALUMNI";

    private final StudentProfileRepository students;
    private final AlumniRepository alumniProfiles;
    private final CurrentUserProvider currentUserProvider;
    private final TransactionTemplate newTransaction;

    public CvHolders(StudentProfileRepository students, AlumniRepository alumni,
            CurrentUserProvider currentUserProvider, PlatformTransactionManager transactionManager) {
        this.students = students;
        this.alumniProfiles = alumni;
        this.currentUserProvider = currentUserProvider;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public StudentProfileEntity find(UUID id) {
        return students.findById(id)
                .or(() -> students.findByUserId(id))
                .or(() -> provisionForAlumni(id))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND",
                        "Profil étudiant introuvable : " + id));
    }

    /** Seul l'Alumni lui-même déclenche la création de son profil CV. */
    private Optional<StudentProfileEntity> provisionForAlumni(UUID id) {
        AuthenticatedUser user = currentUserProvider.require();
        if (!ALUMNI.equals(user.role()) || !id.equals(user.id())) {
            return Optional.empty();
        }
        return alumniProfiles.findByUserId(id).map(profile -> {
            try {
                return newTransaction.execute(status -> students.saveAndFlush(StudentProfileEntity.forAlumni(
                        id, profile.getFirstName(), profile.getLastName(), profile.getEmail())));
            } catch (DataIntegrityViolationException e) {
                // deux premières visites simultanées : l'autre requête a créé le profil
                return students.findByUserId(id).orElseThrow(() -> e);
            }
        });
    }
}
