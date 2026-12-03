package com.uasz.alumni.alumnistudentcompany.controller;

import com.uasz.alumni.alumnistudentcompany.service.TeacherHomeSummaryService;
import com.uasz.alumni.alumnistudentcompany.spi.api.TeachersApi;
import com.uasz.alumni.alumnistudentcompany.spi.model.TeacherHomeSummary;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

/** Synthèse d'accueil de l'enseignant (ALUM-264) : réservée au rôle ENSEIGNANT. */
@RestController
public class TeachersController implements TeachersApi {

    private final TeacherHomeSummaryService homeSummary;

    public TeachersController(TeacherHomeSummaryService homeSummary) {
        this.homeSummary = homeSummary;
    }

    @Override
    @PreAuthorize("hasRole('ENSEIGNANT')")
    public ResponseEntity<TeacherHomeSummary> getMyTeacherHomeSummary() {
        // L'enseignant est déduit du jeton uniquement (aucun identifiant en paramètre).
        return ResponseEntity.ok(homeSummary.summaryForCurrentUser());
    }
}
