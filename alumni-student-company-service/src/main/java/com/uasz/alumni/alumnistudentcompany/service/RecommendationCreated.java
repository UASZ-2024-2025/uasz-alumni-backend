package com.uasz.alumni.alumnistudentcompany.service;

import java.util.UUID;

/** Publié quand une recommandation est enregistrée ; {@code studentUserId} : compte (user-service) de l'étudiant. */
public record RecommendationCreated(UUID recommendationId, UUID studentUserId) {
}
