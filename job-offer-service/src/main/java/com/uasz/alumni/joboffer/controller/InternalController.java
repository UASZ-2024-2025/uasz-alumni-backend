package com.uasz.alumni.joboffer.controller;

import com.uasz.alumni.joboffer.service.OfferService;
import com.uasz.alumni.joboffer.spi.api.InternalApi;
import com.uasz.alumni.joboffer.spi.model.CompanyRenameRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Routes réservées aux autres microservices (jeton de service, rôle SERVICE, voir SecurityConfig). */
@RestController
public class InternalController implements InternalApi {

    private final OfferService offers;

    public InternalController(OfferService offers) {
        this.offers = offers;
    }

    @Override
    public ResponseEntity<Void> renameCompanyOffers(UUID id, CompanyRenameRequest companyRenameRequest) {
        offers.renameCompany(id, companyRenameRequest.getName());
        return ResponseEntity.noContent().build();
    }
}
