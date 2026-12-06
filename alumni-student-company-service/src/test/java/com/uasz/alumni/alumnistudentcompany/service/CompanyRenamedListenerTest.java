package com.uasz.alumni.alumnistudentcompany.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CompanyRenamedListenerTest {

    private final JobOfferClient client = mock(JobOfferClient.class);
    private final CompanyRenamed event = new CompanyRenamed(UUID.randomUUID(), "Sonatel");

    @Test
    void reporteLeNouveauNomSurLesOffres() {
        new CompanyRenamedListener(client).onRenamed(event);

        verify(client).renameCompanyOffers(event.companyId(), "Sonatel");
    }

    @Test
    void unEchecDeJobOfferNAnnuleRien() {
        doThrow(new IllegalStateException("job-offer indisponible")).when(client).renameCompanyOffers(event.companyId(), "Sonatel");

        assertThatCode(() -> new CompanyRenamedListener(client).onRenamed(event)).doesNotThrowAnyException();
    }
}
