package com.uasz.alumni.alumnistudentcompany;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.StudentCvRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** ALUM-197 : le CV se télécharge en PDF et suit les mises à jour. */
@SpringBootTest
@ActiveProfiles("test")
class StudentCvPdfApiIntegrationTest {

    @Autowired
    WebApplicationContext context;
    @Autowired
    StudentProfileRepository students;
    @Autowired
    StudentCvRepository cvs;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.uasz.alumni.alumnistudentcompany.service.UserServiceClient users;
    @Value("${jwt.secret}")
    String secret;
    @Value("${jwt.issuer}")
    String issuer;
    MockMvc mvc;
    StudentProfileEntity aminata;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        cvs.deleteAll();
        students.deleteAll();
        aminata = students.save(new StudentProfileEntity(UUID.randomUUID(), "Aminata", "Diallo", "a.d@zig.univ.sn"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"MODERN_BLUE", "UASZ_VERT", "CLASSIC"})
    void cvIsDownloadedAsPdf(String template) throws Exception {
        save("Developpeuse Java", template);

        byte[] pdf = mvc.perform(get("/v1/students/{id}/cv/pdf", aminata.getId())
                        .with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"CV_Aminata_Diallo.pdf\""))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(text(pdf)).contains("Aminata Diallo", "Developpeuse Java", "Sonatel");
    }

    @Test
    void thePhoneIsShownUnlessTheStudentHidesIt() throws Exception {
        org.mockito.Mockito.when(users.findPhone(aminata.getUserId()))
                .thenReturn(java.util.Optional.of("+221 77 123 45 67"));
        save("Developpeuse Java", "CLASSIC");

        assertThat(text(pdf())).contains("+221 77 123 45 67");

        mvc.perform(put("/v1/students/{id}/cv", aminata.getId())
                        .with(as(aminata.getUserId(), "ETUDIANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"CV\",\"template\":\"CLASSIC\",\"language\":\"Français\",\"showPhone\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.showPhone").value(false));
        org.mockito.Mockito.clearInvocations(users);

        assertThat(text(pdf())).doesNotContain("+221 77 123 45 67");
        org.mockito.Mockito.verifyNoInteractions(users);

        // sans showPhone dans la requête, le choix enregistré est gardé
        save("Data analyst", "CLASSIC");
        mvc.perform(get("/v1/students/{id}/cv", aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(jsonPath("$.showPhone").value(false));
    }

    private byte[] pdf() throws Exception {
        return mvc.perform(get("/v1/students/{id}/cv/pdf", aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    @Test
    void fileUrlPointsToAnUpToDatePdf() throws Exception {
        save("Premier titre", "MODERN_BLUE");
        save("Data analyst", "CLASSIC");
        String path = "/students/" + aminata.getId() + "/cv/pdf?language=Fran%C3%A7ais";

        mvc.perform(get("/v1/students/{id}/cv", aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(jsonPath("$.fileUrl").value(path));
        byte[] pdf = mvc.perform(get(java.net.URI.create("/v1" + path)).with(as(UUID.randomUUID(), "ENSEIGNANT")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(text(pdf)).contains("Data analyst").doesNotContain("Premier titre");
    }

    @Test
    void aTooLongCvIsCutToOnePage_andFlagged() throws Exception {
        // ALUM-272 : le PDF tient toujours sur une page ; un CV trop long est coupé et signalé (onePage = false)
        String experience = "{\"companyName\":\"Entreprise\",\"position\":\"Stagiaire\",\"description\":\"" + "Mission 😀 ".repeat(150) + "\"}";
        mvc.perform(put("/v1/students/{id}/cv", aminata.getId())
                        .with(as(aminata.getUserId(), "ETUDIANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"CV\",\"template\":\"CLASSIC\",\"language\":\"Français\",\"experiences\":["
                                + String.join(",", java.util.Collections.nCopies(8, experience)) + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onePage").value(false));

        byte[] pdf = mvc.perform(get("/v1/students/{id}/cv/pdf", aminata.getId())
                        .with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
        }
    }

    @Test
    void noCvReturns404_andNoTokenReturns401() throws Exception {
        mvc.perform(get("/v1/students/{id}/cv/pdf", aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CV_NOT_FOUND"));
        mvc.perform(get("/v1/students/{id}/cv/pdf", aminata.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownStudentReturns404() throws Exception {
        mvc.perform(get("/v1/students/{id}/cv/pdf", UUID.randomUUID()).with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDENT_NOT_FOUND"));
    }

    @Test
    void malformedStudentIdReturns400() throws Exception {
        mvc.perform(get("/v1/students/{id}/cv/pdf", "pas-un-uuid").with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    private void save(String title, String template) throws Exception {
        mvc.perform(put("/v1/students/{id}/cv", aminata.getId())
                        .with(as(aminata.getUserId(), "ETUDIANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","template":"%s","language":"Français",
                                 "experiences":[{"companyName":"Sonatel","position":"Stagiaire",
                                                 "startDate":"2025-06-01"}],
                                 "skills":["Java"]}
                                """.formatted(title, template)))
                .andExpect(status().isOk());
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private RequestPostProcessor as(UUID userId, String role) {
        String token = Jwts.builder().issuer(issuer).subject(userId.toString())
                .claim("role", role).claim("email", "test@uasz.sn")
                .issuedAt(new Date()).expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret))).compact();
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }
}
