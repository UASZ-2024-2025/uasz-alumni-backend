package com.uasz.alumni.alumnistudentcompany.service;

import java.util.UUID;

/**
 * Publié quand une recommandation est enregistrée. {@code studentUserId} : compte (user-service) de l'étudiant ;
 * {@code companyOwnerId} : compte gestionnaire de la fiche entreprise, {@code null} si la fiche n'en a pas.
 */
public record RecommendationCreated(UUID recommendationId, UUID studentUserId, UUID companyOwnerId) {
}
