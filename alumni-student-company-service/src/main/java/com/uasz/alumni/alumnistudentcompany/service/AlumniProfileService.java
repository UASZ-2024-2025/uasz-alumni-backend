package com.uasz.alumni.alumnistudentcompany.service;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniSpecifications;
import com.uasz.alumni.alumnistudentcompany.spi.model.AlumniPagedResponse;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.repository.AlumniRepository;
import com.uasz.alumni.alumnistudentcompany.spi.model.AlumniProfile;
import com.uasz.alumni.alumnistudentcompany.spi.model.AlumniProfileUpdateRequest;
import com.uasz.alumni.alumnistudentcompany.repository.ProfileEntryRepository;
import com.uasz.alumni.alumnistudentcompany.repository.ProfileFileRepository;
import com.uasz.alumni.alumnistudentcompany.spi.model.BannerTheme;
import java.time.Year;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultation et mise à jour du profil Alumni (ALUM-100). */
@Service
public class AlumniProfileService {

    static final int MAX_SPECIALTY_LENGTH = 100;
    static final int MAX_URL_LENGTH = 255;
    static final int MAX_PAGE_SIZE = 100;

    static final Set<String> BANNER_THEMES = Set.of("UASZ", "EMERAUDE", "NUIT", "SOLEIL");

    private final AlumniRepository alumniRepository;
    private final ProfileAccess access;
    private final ProfileEntryRepository entries;
    private final ProfileFileRepository files;
    private final CvFiles cvFiles;

    public AlumniProfileService(AlumniRepository alumniRepository, ProfileAccess access,
                                ProfileEntryRepository entries, ProfileFileRepository files, CvFiles cvFiles) {
        this.alumniRepository = alumniRepository;
        this.access = access;
        this.entries = entries;
        this.files = files;
        this.cvFiles = cvFiles;
    }

    @Transactional(readOnly = true)
    public AlumniProfile getById(UUID id) {
        return fullDto(access.readable(id));
    }
    @Transactional(readOnly = true)
    public AlumniPagedResponse search(String query, Integer graduationYear, String specialty,
                                      Integer page, Integer size) {
        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? 20 : size;
        if (pageNumber < 0) {
            throw badRequest("page doit être supérieur ou égal à 0");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw badRequest("size doit être compris entre 1 et " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(pageNumber, pageSize, Sort.by("lastName", "firstName", "id"));
        Page<Alumni> result = alumniRepository.findAll(
            AlumniSpecifications.search(query, graduationYear, specialty, access.isAdmin()), pageable);

        List<AlumniProfile> content = result.getContent().stream().map(this::toDto).toList();
        return new AlumniPagedResponse()
            .content(content)
            .totalElements((int) Math.min(result.getTotalElements(), Integer.MAX_VALUE))
            .page(pageNumber)
            .size(pageSize);
    }

    /**
     * Mise à jour du profil par son propriétaire uniquement.
     *
     * @param callerUserId identifiant du compte appelant (JWT)
     */
    @Transactional
    public AlumniProfile update(UUID id, AlumniProfileUpdateRequest request, UUID callerUserId) {
        Alumni alumni = access.find(id);
        if (!alumni.getUserId().equals(callerUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                "Seul le propriétaire du profil peut le modifier");
        }

        Integer year = request.getGraduationYear();
        int maxYear = Year.now().getValue();
        if (year != null && (year < 1900 || year > maxYear)) {
            throw badRequest("graduationYear doit être compris entre 1900 et " + maxYear);
        }
        String specialty = clean("specialty", request.getSpecialty(), MAX_SPECIALTY_LENGTH);
        String linkedinUrl = clean("linkedinUrl", request.getLinkedinUrl(), MAX_URL_LENGTH);
        if (linkedinUrl != null && !linkedinUrl.isEmpty() && !linkedinUrl.matches("(?i)^https?://.+")) {
            throw badRequest("linkedinUrl doit commencer par http:// ou https://");
        }
        String theme = request.getBannerTheme() == null ? null : request.getBannerTheme().getValue();
        if (theme != null && !BANNER_THEMES.contains(theme)) {
            throw badRequest("bannerTheme inconnu : " + theme);
        }

        alumni.updateProfile(year, specialty, linkedinUrl);
        alumni.describe(clean("headline", request.getHeadline(), 220), clean("industry", request.getIndustry(), 100),
            clean("location", request.getLocation(), 150), clean("about", request.getAbout(), 2600), theme);
        alumni.show(request.getProfileVisible(), request.getProfessionalVisible(), request.getContactVisible());
        return fullDto(alumniRepository.save(alumni));
    }

    /** Null = inchangé ; trim ; limite de taille. */
    private static String clean(String field, String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw badRequest(field + " : " + max + " caractères maximum");
        }
        return trimmed;
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    /** Fiche complète : sections, images et CV, selon ce que l'appelant a le droit de voir. */
    private AlumniProfile fullDto(Alumni a) {
        List<ProfileFileRepository.Summary> stored = files.findByAlumniIdOrderByCreatedAtAsc(a.getId());
        AlumniProfile dto = toDto(a)
            .hasPhoto(stored.stream().anyMatch(f -> "PHOTO".equals(f.getKind())))
            .hasBanner(stored.stream().anyMatch(f -> "BANNER".equals(f.getKind())))
            .cvFile(cvFiles.readableBy(a.getUserId(), access.caller()));
        if (!access.showsProfessional(a)) {
            return dto.entries(List.of());
        }
        return dto.entries(entries.findByAlumniIdOrderByCreatedAtAsc(a.getId()).stream()
            .map(e -> ProfileEntryService.toDto(e, stored.stream()
                .filter(f -> e.getId().equals(f.getEntryId())).map(ProfileEntryService::toDto).toList()))
            .toList());
    }

    private AlumniProfile toDto(Alumni a) {
        boolean professional = access.showsProfessional(a);
        boolean contact = access.showsContact(a);
        return new AlumniProfile()
            .id(a.getId())
            .userId(a.getUserId())
            .firstName(a.getFirstName())
            .lastName(a.getLastName())
            .email(contact ? a.getEmail() : null)
            .graduationYear(a.getGraduationYear())
            .specialty(a.getSpecialty())
            .currentCompany(professional ? a.getCurrentCompany() : null)
            .currentPosition(professional ? a.getCurrentPosition() : null)
            .linkedinUrl(contact ? blankToNull(a.getLinkedinUrl()) : null)
            .headline(professional ? blankToNull(a.getHeadline()) : null)
            .industry(professional ? blankToNull(a.getIndustry()) : null)
            .location(professional ? blankToNull(a.getLocation()) : null)
            .about(professional ? blankToNull(a.getAbout()) : null)
            .bannerTheme(BannerTheme.fromValue(a.getBannerTheme()))
            .profileVisible(a.isProfileVisible())
            .professionalVisible(a.isProfessionalVisible())
            .contactVisible(a.isContactVisible());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
