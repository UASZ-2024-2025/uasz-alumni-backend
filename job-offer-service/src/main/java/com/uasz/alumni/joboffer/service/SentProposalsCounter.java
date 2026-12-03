package com.uasz.alumni.joboffer.service;

import java.util.UUID;

/** Nombre de propositions directes envoyées par un recruteur (ALUM-174), quel que soit leur statut. */
@FunctionalInterface
public interface SentProposalsCounter {

    long countSentBy(UUID recruiterId);
}
