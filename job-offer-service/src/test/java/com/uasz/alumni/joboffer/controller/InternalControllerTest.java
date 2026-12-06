package com.uasz.alumni.joboffer.controller;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.uasz.alumni.joboffer.config.ApiPrefixConfig;
import com.uasz.alumni.joboffer.config.SecurityConfig;
import com.uasz.alumni.joboffer.security.AuthenticatedUser;
import com.uasz.alumni.joboffer.jwt.JwtService;
import com.uasz.alumni.joboffer.service.OfferService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Route interne : réservée au rôle SERVICE (jeton de service, ALUM-271). */
@WebMvcTest(InternalController.class)
@Import({SecurityConfig.class, ApiPrefixConfig.class})
@TestPropertySource(properties = "security.api.prefix=/v1")
class InternalControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean OfferService offers;
    @MockitoBean JwtService jwtService;

    private final UUID companyId = UUID.randomUUID();

    private void as(String role) {
        when(jwtService.parse("token")).thenReturn(Optional.of(new AuthenticatedUser(UUID.randomUUID(), "x@uasz.sn", role)));
    }

    @Test
    void unServiceReporteLeNouveauNomSurLesOffres() throws Exception {
        as(JwtService.SERVICE_ROLE);

        mvc.perform(put("/v1/internal/companies/" + companyId + "/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sonatel\"}"))
                .andExpect(status().isNoContent());
        verify(offers).renameCompany(companyId, "Sonatel");
    }

    @Test
    void unUtilisateurNePeutPasAppelerLaRouteInterne() throws Exception {
        as("ADMINISTRATEUR");

        mvc.perform(put("/v1/internal/companies/" + companyId + "/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sonatel\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(offers);
    }
}
