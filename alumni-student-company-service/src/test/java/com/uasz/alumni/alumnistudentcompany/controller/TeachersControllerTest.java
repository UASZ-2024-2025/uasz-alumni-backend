package com.uasz.alumni.alumnistudentcompany.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uasz.alumni.alumnistudentcompany.config.ApiPrefixConfig;
import com.uasz.alumni.alumnistudentcompany.config.SecurityConfig;
import com.uasz.alumni.alumnistudentcompany.exceptions.GlobalExceptionHandler;
import com.uasz.alumni.alumnistudentcompany.jwt.JwtService;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.service.TeacherHomeSummaryService;
import com.uasz.alumni.alumnistudentcompany.spi.model.Promotion;
import com.uasz.alumni.alumnistudentcompany.spi.model.TeacherHomeSummary;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** GET /teachers/me/home-summary : filtre JWT réel, seul le parsing du jeton est simulé. */
@WebMvcTest(controllers = TeachersController.class, properties = "security.api.prefix=/v1")
@Import({SecurityConfig.class, ApiPrefixConfig.class, GlobalExceptionHandler.class})
class TeachersControllerTest {

    private static final String URL = "/v1/teachers/me/home-summary";

    @Autowired MockMvc mvc;
    @MockitoBean TeacherHomeSummaryService service;
    @MockitoBean JwtService jwtService;

    private final UUID user = UUID.randomUUID();

    @BeforeEach
    void tokens() {
        when(jwtService.parse(anyString())).thenReturn(Optional.empty());
        when(jwtService.parse("enseignant"))
            .thenReturn(Optional.of(new AuthenticatedUser(user, "t@uasz.sn", "ENSEIGNANT")));
        when(jwtService.parse("alumni"))
            .thenReturn(Optional.of(new AuthenticatedUser(user, "a@uasz.sn", "ALUMNI")));
    }

    @Test
    void enseignantObtientSaSynthese() throws Exception {
        TeacherHomeSummary summary = new TeacherHomeSummary()
            .promotions(List.of(new Promotion().academicYear(2024).specialty("GL").graduateCount(12)))
            .openOffers(0).unreadNotifications(2).unreadMessages(5);
        when(service.summaryForCurrentUser()).thenReturn(summary);

        mvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer enseignant"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.promotions[0].graduateCount").value(12))
            .andExpect(jsonPath("$.openOffers").value(0))
            .andExpect(jsonPath("$.unreadNotifications").value(2))
            .andExpect(jsonPath("$.unreadMessages").value(5));
    }

    @Test
    void sansJetonDonne401() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    @Test
    void autreRoleDonne403() throws Exception {
        mvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer alumni"))
            .andExpect(status().isForbidden());
    }
}
