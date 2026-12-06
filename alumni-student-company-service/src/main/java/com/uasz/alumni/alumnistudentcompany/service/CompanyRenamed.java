package com.uasz.alumni.alumnistudentcompany.service;

import java.util.UUID;

/** Publié quand une fiche entreprise change de nom : ses offres (job-offer-service) doivent suivre (ALUM-271). */
public record CompanyRenamed(UUID companyId, String name) {
}
