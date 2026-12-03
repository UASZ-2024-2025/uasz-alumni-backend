package com.uasz.alumni.joboffer.service;

import com.uasz.alumni.joboffer.repository.ProposalRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Propositions directes envoyées par un recruteur, tous statuts confondus (ALUM-249). */
@Component
class JpaSentProposalsCounter implements SentProposalsCounter {

    private final ProposalRepository proposals;

    JpaSentProposalsCounter(ProposalRepository proposals) {
        this.proposals = proposals;
    }

    @Override
    public long countSentBy(UUID recruiterId) {
        return proposals.countByRecruiterId(recruiterId);
    }
}
