package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.security.CurrentUserProvider;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Qui lit et modifie un profil Alumni (ALUM-323). Le propriétaire et l'administrateur voient tout ; les autres ne
 * voient pas un profil masqué (404) ni, selon ses réglages, ses informations professionnelles ou ses coordonnées.
 * Seul le propriétaire modifie.
 */
@Component
public class ProfileAccess {

    private final AlumniRepository alumni;
    private final CurrentUserProvider currentUser;

    public ProfileAccess(AlumniRepository alumni, CurrentUserProvider currentUser) {
        this.alumni = alumni;
        this.currentUser = currentUser;
    }

    public AuthenticatedUser caller() {
        return currentUser.require();
    }

    public boolean isAdmin() {
        return StudentReadAccess.ADMIN.equals(caller().role());
    }

    public boolean seesAll(Alumni profile) {
        return isAdmin() || profile.getUserId().equals(caller().id());
    }

    public boolean showsProfessional(Alumni profile) {
        return profile.isProfessionalVisible() || seesAll(profile);
    }

    public boolean showsContact(Alumni profile) {
        return profile.isContactVisible() || seesAll(profile);
    }

    /** {@code id} : identifiant du profil, ou du compte (claim « sub »). */
    public Alumni find(UUID id) {
        return alumni.findById(id).or(() -> alumni.findByUserId(id)).orElseThrow(() -> notFound(id));
    }

    public Alumni readable(UUID id) {
        Alumni profile = find(id);
        if (!profile.isProfileVisible() && !seesAll(profile)) {
            throw notFound(id);
        }
        return profile;
    }

    public Alumni owned(UUID id) {
        Alumni profile = find(id);
        if (!profile.getUserId().equals(caller().id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul le propriétaire du profil peut le modifier");
        }
        return profile;
    }

    private static ApiException notFound(UUID id) {
        return new ApiException(HttpStatus.NOT_FOUND, "ALUMNI_NOT_FOUND", "Alumni introuvable : " + id);
    }
}
