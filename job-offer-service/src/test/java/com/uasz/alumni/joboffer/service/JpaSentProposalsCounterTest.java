package com.uasz.alumni.joboffer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.uasz.alumni.joboffer.repository.ProposalRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JpaSentProposalsCounterTest {

    @Mock
    ProposalRepository proposals;

    @InjectMocks
    JpaSentProposalsCounter counter;

    @Test
    void countSentBy_renvoie_le_nombre_de_propositions_du_recruteur() {
        UUID recruiter = UUID.randomUUID();
        when(proposals.countByRecruiterId(recruiter)).thenReturn(3L);

        assertThat(counter.countSentBy(recruiter)).isEqualTo(3L);
    }

    @Test
    void countSentBy_renvoie_zero_quand_le_recruteur_n_a_rien_envoye() {
        UUID recruiter = UUID.randomUUID();
        when(proposals.countByRecruiterId(recruiter)).thenReturn(0L);

        assertThat(counter.countSentBy(recruiter)).isZero();
    }
}
