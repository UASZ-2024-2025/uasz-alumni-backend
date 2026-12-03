package com.uasz.alumni.joboffer.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

/** Tâche planifiée d'expiration des propositions (ALUM-174). */
class ProposalExpirationJobTest {

    private final ProposalService proposals = mock(ProposalService.class);
    private final ProposalExpirationJob job = new ProposalExpirationJob(proposals);

    @Test
    void expireLesPropositionsEchues() {
        when(proposals.expirePendingProposals()).thenReturn(3);

        job.expireOverdue();

        verify(proposals).expirePendingProposals();
    }

    @Test
    void aucunePropositionEchue_neFaitRienDePlus() {
        when(proposals.expirePendingProposals()).thenReturn(0);

        job.expireOverdue();

        verify(proposals).expirePendingProposals();
    }

    @Test
    void uneErreur_nArretePasLaTache() {
        when(proposals.expirePendingProposals()).thenThrow(new IllegalStateException("base indisponible"));

        // La tâche planifiée ne doit jamais propager l'exception : le prochain passage réessaiera.
        assertDoesNotThrow(job::expireOverdue);
    }

    @Test
    void auDemarrage_rattrapeLesPropositionsEchues() {
        when(proposals.expirePendingProposals()).thenReturn(1);

        job.onStartup();

        verify(proposals, times(1)).expirePendingProposals();
    }
}
