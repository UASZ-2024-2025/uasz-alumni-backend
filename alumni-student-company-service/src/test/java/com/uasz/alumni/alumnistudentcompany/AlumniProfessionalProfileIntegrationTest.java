package com.uasz.alumni.alumnistudentcompany;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** ALUM-323 : sections, fichiers, visibilités et CV du profil professionnel Alumni, des routes à la base. */
@SpringBootTest
@ActiveProfiles("test")
class AlumniProfessionalProfileIntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};
    private static final byte[] PDF = "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    WebApplicationContext context;
    @Autowired
    AlumniRepository alumni;
    MockMvc mvc;
    Alumni awa;
    String url;
    RequestPostProcessor owner;
    final RequestPostProcessor visitor = as(UUID.randomUUID(), "ALUMNI");
    final RequestPostProcessor admin = as(UUID.randomUUID(), "ADMINISTRATEUR");

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        awa = alumni.save(Alumni.provisioned(UUID.randomUUID(), "Awa", "Diop", "awa" + UUID.randomUUID() + "@uasz.sn"));
        url = "/v1/alumni/" + awa.getId();
        owner = as(awa.getUserId(), "ALUMNI");
    }

    @Test
    void theOwnerFillsTheHeaderAndTheSections() throws Exception {
        json(HttpMethod.PUT, url, owner, "{\"headline\":\" Développeuse \",\"location\":\"Dakar\",\"about\":\"Java\","
                + "\"bannerTheme\":\"NUIT\",\"linkedinUrl\":\"https://linkedin.com/in/awa\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.headline").value("Développeuse"))
                .andExpect(jsonPath("$.bannerTheme").value("NUIT"));

        String entry = id(json(HttpMethod.POST, url + "/entries", owner,
                "{\"section\":\"SKILL\",\"title\":\"Java\",\"featured\":true,\"tags\":[\"Spring\",\"spring\",\" \"]}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tags.length()").value(1)));
        json(HttpMethod.PUT, url + "/entries/" + entry, owner, "{\"section\":\"SKILL\",\"title\":\"Java 21\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Java 21"));
        json(HttpMethod.PUT, url + "/entries/" + entry, owner, "{\"section\":\"PROJECT\",\"title\":\"x\"}")
                .andExpect(status().isBadRequest());
        json(HttpMethod.POST, url + "/experiences", owner, "{\"companyName\":\"Sonatel\",\"position\":\"Dev\","
                + "\"startDate\":\"2024-01-01\",\"isCurrent\":true,\"employmentType\":\"CDI\",\"skills\":[\"Java\"]}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.skills[0]").value("Java"));

        mvc.perform(get(url).with(visitor)).andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[0].title").value("Java 21"))
                .andExpect(jsonPath("$.currentCompany").value("Sonatel"));
        mvc.perform(get(url + "/experiences").with(visitor)).andExpect(jsonPath("$[0].employmentType").value("CDI"));

        mvc.perform(delete(url + "/entries/" + entry).with(owner)).andExpect(status().isNoContent());
        mvc.perform(get(url).with(visitor)).andExpect(jsonPath("$.entries.length()").value(0));
    }

    @Test
    void onlyTheOwnerChangesTheProfileAndInputIsChecked() throws Exception {
        String skill = "{\"section\":\"SKILL\",\"title\":\"Java\"}";
        json(HttpMethod.POST, url + "/entries", visitor, skill).andExpect(status().isForbidden());
        json(HttpMethod.POST, url + "/entries", admin, skill).andExpect(status().isForbidden());
        json(HttpMethod.POST, url + "/entries", owner,
                "{\"section\":\"PROJECT\",\"title\":\"x\",\"url\":\"javascript:alert(1)\"}")
                .andExpect(status().isBadRequest());
        json(HttpMethod.POST, url + "/entries", owner, "{\"section\":\"EDUCATION\",\"title\":\"M2\","
                + "\"startDate\":\"2024-01-01\",\"endDate\":\"2023-01-01\"}").andExpect(status().isBadRequest());
        upload(HttpMethod.PUT, url + "/photo", PDF, visitor).andExpect(status().isForbidden());
        upload(HttpMethod.PUT, url + "/photo", PDF, owner).andExpect(status().isBadRequest());
    }

    @Test
    void hiddenProfessionalInformationAndContactStayPrivate() throws Exception {
        String project = id(json(HttpMethod.POST, url + "/entries", owner,
                "{\"section\":\"PROJECT\",\"title\":\"Portail\"}").andExpect(status().isCreated()));
        String file = id(upload(HttpMethod.POST, url + "/entries/" + project + "/files", PDF, owner)
                .andExpect(status().isCreated()));
        mvc.perform(get(url + "/files/" + file).with(visitor)).andExpect(status().isOk());

        json(HttpMethod.PUT, url, owner, "{\"professionalVisible\":false,\"contactVisible\":false,\"about\":\"Secret\","
                + "\"headline\":\"Dev chez Sonatel\",\"industry\":\"Télécoms\",\"location\":\"Dakar\"}")
                .andExpect(status().isOk());

        mvc.perform(get(url).with(visitor)).andExpect(jsonPath("$.entries.length()").value(0))
                .andExpect(jsonPath("$.about").doesNotExist()).andExpect(jsonPath("$.email").doesNotExist());
        mvc.perform(get(url).with(visitor)).andExpect(jsonPath("$.headline").doesNotExist())
                .andExpect(jsonPath("$.industry").doesNotExist()).andExpect(jsonPath("$.location").doesNotExist());
        mvc.perform(get(url + "/files/" + file).with(visitor)).andExpect(status().isNotFound());
        mvc.perform(get(url).with(owner)).andExpect(jsonPath("$.entries[0].files.length()").value(1))
                .andExpect(jsonPath("$.about").value("Secret"));
        mvc.perform(delete(url + "/entries/" + project).with(owner)).andExpect(status().isNoContent());
        mvc.perform(get(url + "/files/" + file).with(owner)).andExpect(status().isNotFound());
    }

    @Test
    void aHiddenProfileIsNotFoundByOthers() throws Exception {
        upload(HttpMethod.PUT, url + "/banner", PNG, owner).andExpect(status().isNoContent());
        mvc.perform(get(url + "/banner").with(visitor)).andExpect(status().isOk());

        json(HttpMethod.PUT, url, owner, "{\"profileVisible\":false}").andExpect(status().isOk());

        for (String path : List.of("", "/banner", "/experiences")) {
            mvc.perform(get(url + path).with(visitor)).andExpect(status().isNotFound());
        }
        mvc.perform(get("/v1/alumni").with(visitor))
                .andExpect(jsonPath("$.content[?(@.id=='" + awa.getId() + "')]").isEmpty());
        mvc.perform(get(url).with(owner)).andExpect(status().isOk()).andExpect(jsonPath("$.hasBanner").value(true));
        mvc.perform(get(url).with(admin)).andExpect(status().isOk());
    }

    @Test
    void aHiddenCvIsNeitherProposedNorDownloadable() throws Exception {
        String cv = id(upload(HttpMethod.POST, "/v1/cv-files", PDF, owner).andExpect(status().isCreated()));
        mvc.perform(get(url).with(visitor)).andExpect(jsonPath("$.cvFile.id").value(cv));

        json(HttpMethod.PUT, "/v1/students/" + awa.getUserId() + "/cv/visibility", owner, "{\"hidden\":true}")
                .andExpect(status().isOk());

        mvc.perform(get(url).with(visitor)).andExpect(status().isOk()).andExpect(jsonPath("$.cvFile").doesNotExist());
        mvc.perform(get("/v1/cv-files/" + cv).with(visitor)).andExpect(status().isNotFound());
        mvc.perform(get(url).with(owner)).andExpect(jsonPath("$.cvFile.id").value(cv));
    }

    @Test
    void aRemovedCvIsNoLongerProposedButStaysReadableByItsId() throws Exception {
        upload(HttpMethod.POST, "/v1/cv-files", PDF, owner).andExpect(status().isCreated());
        String cv = id(upload(HttpMethod.POST, "/v1/cv-files", PDF, owner).andExpect(status().isCreated()));

        mvc.perform(delete("/v1/cv-files/mine").with(owner)).andExpect(status().isNoContent());

        mvc.perform(get("/v1/cv-files/mine").with(owner)).andExpect(status().isNotFound());
        mvc.perform(get(url).with(visitor)).andExpect(jsonPath("$.cvFile").doesNotExist());
        // jointe à une candidature, la copie reste lisible
        mvc.perform(get("/v1/cv-files/" + cv).with(admin)).andExpect(status().isOk());
        mvc.perform(get("/v1/cv-files/" + cv).with(owner)).andExpect(status().isOk());
        mvc.perform(get("/v1/cv-files/" + cv).with(visitor)).andExpect(status().isNotFound());
        mvc.perform(get("/v1/cv-files/" + cv).with(as(UUID.randomUUID(), "ENSEIGNANT")))
                .andExpect(status().isNotFound());
    }

    private ResultActions json(HttpMethod method, String path, RequestPostProcessor user, String body) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(method, path)
                .with(user).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions upload(HttpMethod method, String path, byte[] data, RequestPostProcessor user)
            throws Exception {
        return mvc.perform(multipart(method, path).file(new MockMultipartFile("file", "a.bin", null, data)).with(user));
    }

    private static String id(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        assertThat(body).contains("\"id\"");
        return com.jayway.jsonpath.JsonPath.read(body, "$.id");
    }

    private static RequestPostProcessor as(UUID userId, String role) {
        return authentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(userId, userId + "@uasz.sn", role), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
