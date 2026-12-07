package com.uasz.alumni.alumnistudentcompany.controller;

import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.service.CompanyOwnerService;
import com.uasz.alumni.alumnistudentcompany.service.CompanyService;
import com.uasz.alumni.alumnistudentcompany.service.RecommendationService;
import com.uasz.alumni.alumnistudentcompany.spi.api.CompaniesApi;
import com.uasz.alumni.alumnistudentcompany.spi.model.Company;
import com.uasz.alumni.alumnistudentcompany.spi.model.CompanyCreateRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.CompanyOwnerRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.CompanyPagedResponse;
import com.uasz.alumni.alumnistudentcompany.spi.model.CompanyUpdateRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.ReceivedRecommendation;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Implémentation de l'interface générée {@link CompaniesApi} : les routes viennent du contrat. */
@RestController
public class CompaniesController implements CompaniesApi {

    private final CompanyService service;
    private final CompanyOwnerService owners;
    private final RecommendationService recommendations;

    public CompaniesController(CompanyService service, CompanyOwnerService owners,
                               RecommendationService recommendations) {
        this.service = service;
        this.owners = owners;
        this.recommendations = recommendations;
    }

    @Override
    @PreAuthorize("hasRole('ENTREPRISE')")
    public ResponseEntity<List<ReceivedRecommendation>> getMyCompanyRecommendations() {
        return ResponseEntity.ok(recommendations.receivedBy(caller()));
    }

    @Override
    public ResponseEntity<CompanyPagedResponse> searchCompanies(String query, Boolean isPartner, Integer page, Integer size) {
        return ResponseEntity.ok(service.search(query, isPartner, page, size));
    }

    @Override
    @PreAuthorize("hasAnyRole('ALUMNI','ENTREPRISE','ADMINISTRATEUR')")
    public ResponseEntity<Company> createCompany(CompanyCreateRequest companyCreateRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(companyCreateRequest, caller()));
    }

    @Override
    @PreAuthorize("hasRole('ENTREPRISE')")
    public ResponseEntity<Company> getMyCompany() {
        return ResponseEntity.ok(service.mine(caller()));
    }

    @Override
    public ResponseEntity<Company> getCompanyById(UUID id) {
        return ResponseEntity.ok(service.get(id));
    }

    @Override
    public ResponseEntity<Company> updateCompany(UUID id, CompanyUpdateRequest companyUpdateRequest) {
        return ResponseEntity.ok(service.update(id, companyUpdateRequest, caller()));
    }

    @Override
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<Company> assignCompanyOwner(UUID id, CompanyOwnerRequest companyOwnerRequest) {
        return ResponseEntity.ok(owners.assignOwner(id, companyOwnerRequest.getOwnerId(), caller()));
    }

    /** La signature imposée par le SPI ne donne pas accès au jeton : on lit l'appelant dans le contexte de sécurité. */
    private static AuthenticatedUser caller() {
        return (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
