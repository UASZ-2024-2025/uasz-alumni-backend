package com.uasz.alumni.joboffer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.uasz.alumni.joboffer.repository.ProposalRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProposalsSentCounterTest {

    @Test
    void compteLesPropositionsDuRecruteur() {
        ProposalRepository proposals = mock(ProposalRepository.class);
        UUID recruiterId = UUID.randomUUID();
        when(proposals.countByRecruiterId(recruiterId)).thenReturn(3L);

        assertThat(new ProposalsSentCounter(proposals).countSentBy(recruiterId)).isEqualTo(3);
    }
}
