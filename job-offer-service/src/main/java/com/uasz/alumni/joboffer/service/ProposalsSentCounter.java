package com.uasz.alumni.joboffer.service;

import com.uasz.alumni.joboffer.repository.ProposalRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Compte les propositions directes (ALUM-174) envoyées par un recruteur, tous statuts confondus. */
@Component
class ProposalsSentCounter implements SentProposalsCounter {

    private final ProposalRepository proposals;

    ProposalsSentCounter(ProposalRepository proposals) {
        this.proposals = proposals;
    }

    @Override
    @Transactional(readOnly = true)
    public long countSentBy(UUID recruiterId) {
        return proposals.countByRecruiterId(recruiterId);
    }
}
