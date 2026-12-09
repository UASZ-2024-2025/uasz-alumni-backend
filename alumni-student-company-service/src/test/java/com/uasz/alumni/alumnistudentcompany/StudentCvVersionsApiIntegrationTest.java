package com.uasz.alumni.alumnistudentcompany;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.model.CompanyEntity;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.repository.CompanyRepository;
import com.uasz.alumni.alumnistudentcompany.repository.CvFileRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentCvRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.alumnistudentcompany.service.UserServiceClient;
import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * ALUM-272 à ALUM-275 : CV français et anglais distincts, PDF d'une page, CV caché, CV des Alumni, CV importé.
 */
@SpringBootTest
@ActiveProfiles("test")
class StudentCvVersionsApiIntegrationTest {

    private static final String CV = "/v1/students/{id}/cv";

    @Autowired
    WebApplicationContext context;
    @Autowired
    StudentProfileRepository students;
    @Autowired
    StudentCvRepository cvs;
    @Autowired
    CvFileRepository files;
    @Autowired
    CompanyRepository companies;
    @Autowired
    AlumniRepository alumni;
    @MockitoBean
    UserServiceClient users;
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
        files.deleteAll();
        students.deleteAll();
        aminata = students.save(new StudentProfileEntity(UUID.randomUUID(), "Aminata", "Diallo", "a.d@zig.univ.sn"));
        Mockito.when(users.findPhone(Mockito.any())).thenReturn(Optional.of("+221 77 123 45 67"));
    }

    // ---------- ALUM-272 : deux versions ----------

    @Test
    void frenchAndEnglishCvsAreSavedSeparately() throws Exception {
        saveFrench("MODERN_BLUE").andExpect(status().isOk())
                .andExpect(jsonPath("$.nationality").value("Sénégalaise"));
        String french = cvs.findByStudentIdAndLanguage(aminata.getId(), "Français").orElseThrow().getId().toString();

        saveEnglish("RESUME_MODERN").andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("Anglais"))
                // jamais d'informations personnelles dans un CV anglais
                .andExpect(jsonPath("$.nationality").doesNotExist())
                .andExpect(jsonPath("$.birthDate").doesNotExist())
                .andExpect(jsonPath("$.hasPhoto").value(false));

        // modifier l'anglais ne touche pas au français
        mvc.perform(get(CV, aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(jsonPath("$.id").value(french))
                .andExpect(jsonPath("$.title").value("Développeuse Java"));
        mvc.perform(get(CV, aminata.getId()).param("language", "Anglais").with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(jsonPath("$.title").value("Java developer"))
                .andExpect(jsonPath("$.fileUrl").value("/students/" + aminata.getId() + "/cv/pdf?language=Anglais"));
        mvc.perform(get("/v1/students/{id}/cvs", aminata.getId()).with(as(UUID.randomUUID(), "ENSEIGNANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].language").value("Français"))
                .andExpect(jsonPath("$[1].language").value("Anglais"));
    }

    @Test
    void eachLanguageOnlyAcceptsItsOwnTemplates() throws Exception {
        saveEnglish("MODERN_BLUE").andExpect(status().isBadRequest());
        saveFrench("RESUME_CLASSIC").andExpect(status().isBadRequest());
        mvc.perform(get(CV, aminata.getId()).param("language", "Wolof").with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anEnglishOnlyCvIsReturnedByDefault_andAMissingVersionIs404() throws Exception {
        saveEnglish("RESUME_CLASSIC").andExpect(status().isOk());

        mvc.perform(get(CV, aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(jsonPath("$.language").value("Anglais"));
        mvc.perform(get(CV, aminata.getId()).param("language", "Français").with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CV_NOT_FOUND"));
    }

    @ParameterizedTest
    @CsvSource({"Français,MODERN_BLUE", "Français,UASZ_VERT", "Français,CLASSIC",
                "Anglais,RESUME_CLASSIC", "Anglais,RESUME_MODERN"})
    void aCompleteCvFitsOnOnePage_inEveryTemplate(String language, String template) throws Exception {
        (language.equals("Anglais") ? saveEnglish(template) : saveFrench(template))
                .andExpect(jsonPath("$.onePage").value(true));

        byte[] pdf = pdf(language);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Aminata Diallo", "Sonatel", "+221 77 123 45 67");
            if (language.equals("Anglais")) {
                // ni âge, ni nationalité, ni permis ; dates au format anglais
                assertThat(text).contains("PROFESSIONAL SUMMARY", "Sep 2024 – Present", "• Built REST APIs")
                        .doesNotContain("Sénégalaise", " ans", "Permis");
            } else {
                assertThat(text).contains("Nationalité : Sénégalaise", "Permis B", "FORMATION");
            }
        }
    }

    @Test
    void theEnglishPdfIsNamedResume() throws Exception {
        saveEnglish("RESUME_CLASSIC");
        mvc.perform(get(CV + "/pdf", aminata.getId()).param("language", "Anglais")
                        .with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"Resume_Aminata_Diallo.pdf\""));
    }

    // ---------- ALUM-275 : CV caché ----------

    @Test
    void aHiddenCvDisappearsForOthers_inBothLanguages_untilItIsShownAgain() throws Exception {
        saveFrench("CLASSIC");
        saveEnglish("RESUME_CLASSIC");
        UUID company = company();

        visibility(aminata.getUserId(), "ETUDIANT", true).andExpect(status().isOk())
                .andExpect(jsonPath("$.cvHidden").value(true));

        for (String language : new String[] {"Français", "Anglais"}) {
            mvc.perform(get(CV, aminata.getId()).param("language", language).with(as(company, "ENTREPRISE")))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("CV_HIDDEN"));
            mvc.perform(get(CV + "/pdf", aminata.getId()).param("language", language).with(as(company, "ENTREPRISE")))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(get("/v1/students/{id}/cvs", aminata.getId()).with(as(company, "ENTREPRISE")))
                .andExpect(jsonPath("$", hasSize(0)));
        // l'auteur le voit toujours
        mvc.perform(get(CV, aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT"))).andExpect(status().isOk());

        visibility(aminata.getUserId(), "ETUDIANT", false).andExpect(jsonPath("$.cvHidden").value(false));
        mvc.perform(get(CV, aminata.getId()).with(as(company, "ENTREPRISE"))).andExpect(status().isOk());
    }

    @Test
    void onlyTheAuthorOrAnAdministratorHidesTheCv() throws Exception {
        visibility(UUID.randomUUID(), "ETUDIANT", true).andExpect(status().isForbidden());
        visibility(UUID.randomUUID(), "ADMINISTRATEUR", true).andExpect(status().isOk());
    }

    // ---------- ALUM-273 : CV des Alumni ----------

    @Test
    void anAlumniHasACv_butIsNotListedAmongStudents() throws Exception {
        UUID userId = UUID.randomUUID();
        alumni.save(Alumni.provisioned(userId, "Ousmane", "Sarr", "o.s@uasz.sn"));

        mvc.perform(put(CV, userId).with(as(userId, "ALUMNI"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ingénieur data\",\"template\":\"UASZ_VERT\",\"language\":\"Français\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(CV, userId).with(as(UUID.randomUUID(), "ENSEIGNANT")))
                .andExpect(jsonPath("$.title").value("Ingénieur data"));

        mvc.perform(get("/v1/students").param("query", "Sarr").with(as(UUID.randomUUID(), "ENSEIGNANT")))
                .andExpect(jsonPath("$.totalElements").value(0));
        // personne d'autre ne crée le CV d'un Alumni
        UUID other = UUID.randomUUID();
        alumni.save(Alumni.provisioned(other, "Awa", "Fall", "a.f@uasz.sn"));
        mvc.perform(get(CV, other).with(as(userId, "ALUMNI")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDENT_NOT_FOUND"));
    }

    // ---------- ALUM-273 : CV importé ----------

    @Test
    void aPdfCvIsImported_andReadByARecruiter() throws Exception {
        UUID company = company();
        String body = upload(aminata.getUserId(), "ETUDIANT", "Mon CV é.pdf", pdfBytes(1024))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("Mon CV é.pdf"))
                .andExpect(jsonPath("$.sizeBytes").value(1024))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        mvc.perform(get("/v1/cv-files/mine").with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(jsonPath("$.id").value(id));
        byte[] content = mvc.perform(get("/v1/cv-files/{id}", id).with(as(company, "ENTREPRISE")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(content).startsWith("%PDF-".getBytes(StandardCharsets.US_ASCII));

        // caché : plus lisible par l'entreprise
        visibility(aminata.getUserId(), "ETUDIANT", true);
        mvc.perform(get("/v1/cv-files/{id}", id).with(as(company, "ENTREPRISE")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/v1/cv-files/{id}", id).with(as(UUID.randomUUID(), "ETUDIANT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void anImportedCvMustBeASmallPdf_sentByAStudentOrAnAlumni() throws Exception {
        upload(aminata.getUserId(), "ETUDIANT", "cv.pdf", "pas un pdf".getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CV_FORMAT"));
        upload(aminata.getUserId(), "ETUDIANT", "cv.pdf", pdfBytes(5 * 1024 * 1024 + 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CV_FILE_TOO_LARGE"));
        upload(UUID.randomUUID(), "ENTREPRISE", "cv.pdf", pdfBytes(100)).andExpect(status().isForbidden());
        upload(UUID.randomUUID(), "ALUMNI", "cv.pdf", pdfBytes(100)).andExpect(status().isCreated());
        mvc.perform(get("/v1/cv-files/mine").with(as(UUID.randomUUID(), "ETUDIANT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CV_FILE_NOT_FOUND"));
    }

    // ---------- outils ----------

    private ResultActions saveFrench(String template) throws Exception {
        return mvc.perform(put(CV, aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title":"Développeuse Java","template":"%s","language":"Français",
                         "birthDate":"2001-03-15","nationality":"Sénégalaise","drivingLicence":"Permis B",
                         "summary":"Développeuse back-end, Java et Spring Boot.",
                         "experiences":[{"companyName":"Sonatel","position":"Stagiaire","startDate":"2024-09-01",
                                         "description":"API REST et tests"}],
                         "educations":[{"institution":"UASZ","degree":"Master","fieldOfStudy":"Génie logiciel",
                                        "startDate":"2023-10-01"}],
                         "skills":["Java","Spring Boot","Docker"],
                         "languages":[{"language":"Anglais","proficiency":"Avancé"}]}
                        """.formatted(template)));
    }

    private ResultActions saveEnglish(String template) throws Exception {
        return mvc.perform(put(CV, aminata.getId()).with(as(aminata.getUserId(), "ETUDIANT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title":"Java developer","template":"%s","language":"Anglais",
                         "birthDate":"2001-03-15","nationality":"Sénégalaise","drivingLicence":"Permis B",
                         "summary":"Back-end developer focused on Java and Spring Boot.",
                         "experiences":[{"companyName":"Sonatel","position":"Intern","startDate":"2024-09-01",
                                         "description":"- Built REST APIs\\n- Wrote integration tests"}],
                         "educations":[{"institution":"UASZ","degree":"Master's degree","fieldOfStudy":"Software engineering",
                                        "startDate":"2023-10-01"}],
                         "skills":["Java","Spring Boot","Docker"],
                         "languages":[{"language":"French","proficiency":"Native"}]}
                        """.formatted(template)));
    }

    private byte[] pdf(String language) throws Exception {
        return mvc.perform(get(CV + "/pdf", aminata.getId()).param("language", language)
                        .with(as(aminata.getUserId(), "ETUDIANT")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    private ResultActions visibility(UUID user, String role, boolean hidden) throws Exception {
        return mvc.perform(put(CV + "/visibility", aminata.getId()).with(as(user, role))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"hidden\":" + hidden + "}"));
    }

    private ResultActions upload(UUID user, String role, String name, byte[] data) throws Exception {
        return mvc.perform(multipart("/v1/cv-files")
                .file(new MockMultipartFile("file", name, MediaType.APPLICATION_PDF_VALUE, data))
                .with(as(user, role)));
    }

    private static byte[] pdfBytes(int size) {
        byte[] data = new byte[size];
        byte[] signature = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(signature, 0, data, 0, Math.min(signature.length, size));
        return data;
    }

    /** Entreprise validée ; renvoie le compte de son gestionnaire. */
    private UUID company() {
        UUID owner = UUID.randomUUID();
        CompanyEntity c = new CompanyEntity();
        c.setOwnerId(owner);
        c.setName("Teranga Tech " + owner);
        c.setSector("Numérique");
        c.setContactEmail("rh@teranga.sn");
        c.setPartner(true);
        companies.save(c);
        return owner;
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
