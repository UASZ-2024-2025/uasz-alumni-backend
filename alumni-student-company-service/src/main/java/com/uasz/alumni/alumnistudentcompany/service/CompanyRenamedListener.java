package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.config.AsyncResilienceConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Reporte le nouveau nom d'une entreprise sur ses offres (ALUM-271). Après le commit et en asynchrone : la
 * modification de la fiche n'attend pas job-offer-service ; un échec est journalisé et n'annule rien (ADR-0006).
 */
@Component
public class CompanyRenamedListener {

    private static final Logger log = LoggerFactory.getLogger(CompanyRenamedListener.class);

    private final JobOfferClient client;

    public CompanyRenamedListener(JobOfferClient client) {
        this.client = client;
    }

    @Async(AsyncResilienceConfig.INTER_SERVICE_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRenamed(CompanyRenamed event) {
        try {
            client.renameCompanyOffers(event.companyId(), event.name());
        } catch (RuntimeException e) {
            log.error("Nom de l'entreprise {} non reporté sur ses offres : {}", event.companyId(), e.toString());
        }
    }
}
