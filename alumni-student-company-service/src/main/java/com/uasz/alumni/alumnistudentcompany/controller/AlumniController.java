package com.uasz.alumni.alumnistudentcompany.controller;

import com.uasz.alumni.alumnistudentcompany.model.ProfileFile.Kind;
import com.uasz.alumni.alumnistudentcompany.service.ProfileEntryService;
import com.uasz.alumni.alumnistudentcompany.service.ProfileFileService;
import com.uasz.alumni.alumnistudentcompany.spi.model.EmploymentType;
import com.uasz.alumni.alumnistudentcompany.spi.model.ProfileEntry;
import com.uasz.alumni.alumnistudentcompany.spi.model.ProfileEntryRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.ProfileFile;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import com.uasz.alumni.alumnistudentcompany.model.Experience;
import com.uasz.alumni.alumnistudentcompany.model.Recommendation;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.service.AlumniExperienceService;
import com.uasz.alumni.alumnistudentcompany.service.AlumniHomeSummaryService;
import com.uasz.alumni.alumnistudentcompany.service.AlumniProfileService;
import com.uasz.alumni.alumnistudentcompany.service.RecommendationService;
import com.uasz.alumni.alumnistudentcompany.spi.api.AlumniApi;
import com.uasz.alumni.alumnistudentcompany.spi.model.AlumniHomeSummary;
import com.uasz.alumni.alumnistudentcompany.spi.model.AlumniPagedResponse;
import com.uasz.alumni.alumnistudentcompany.spi.model.AlumniProfile;
import com.uasz.alumni.alumnistudentcompany.spi.model.AlumniProfileUpdateRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.RecommendationRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.RecommendationResponse;
import com.uasz.alumni.alumnistudentcompany.spi.model.WorkExperience;
import com.uasz.alumni.alumnistudentcompany.spi.model.WorkExperienceRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AlumniController implements AlumniApi {

    private final AlumniExperienceService experiences;
    private final AlumniProfileService profiles;
    private final AlumniHomeSummaryService homeSummary;
    private final RecommendationService recommendations;
    private final ProfileEntryService entries;
    private final ProfileFileService files;

    public AlumniController(AlumniExperienceService experiences, AlumniProfileService profiles,
                            AlumniHomeSummaryService homeSummary, RecommendationService recommendations,
                            ProfileEntryService entries, ProfileFileService files) {
        this.entries = entries;
        this.files = files;
        this.experiences = experiences;
        this.profiles = profiles;
        this.homeSummary = homeSummary;
        this.recommendations = recommendations;
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<AlumniHomeSummary> getMyAlumniHomeSummary() {
        // L'Alumni est déduit du jeton uniquement (aucun identifiant en paramètre).
        return ResponseEntity.ok(homeSummary.summaryForCurrentUser());
    }

    @Override
    public ResponseEntity<AlumniPagedResponse> searchAlumni(String query, UUID companyId, Integer graduationYear,
                                                            String specialty, Integer page, Integer size) {
        // companyId : pas encore filtrable (l'entité n'a que le nom de l'entreprise)
        return ResponseEntity.ok(profiles.search(query, graduationYear, specialty, page, size));
    }

    @Override
    public ResponseEntity<AlumniProfile> getAlumniById(UUID id) {
        return ResponseEntity.ok(profiles.getById(id));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<AlumniProfile> updateAlumniProfile(UUID id, AlumniProfileUpdateRequest alumniProfileUpdateRequest) {
        AuthenticatedUser caller = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return ResponseEntity.ok(profiles.update(id, alumniProfileUpdateRequest, caller.id()));
    }

    @Override
    public ResponseEntity<List<WorkExperience>> getAlumniExperiences(UUID id) {
        return ResponseEntity.ok(experiences.listExperiences(id).stream().map(AlumniController::toDto).toList());
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<WorkExperience> addAlumniExperience(UUID id, WorkExperienceRequest workExperienceRequest) {
        // La signature imposée par le SPI ne donne pas accès au jeton : on lit l'appelant dans le contexte de sécurité.
        AuthenticatedUser caller = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Experience saved = experiences.addExperience(id, workExperienceRequest, caller.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(saved));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<WorkExperience> updateAlumniExperience(UUID id, UUID experienceId,
                                                                 WorkExperienceRequest workExperienceRequest) {
        AuthenticatedUser caller = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return ResponseEntity.ok(toDto(experiences.updateExperience(id, experienceId, workExperienceRequest, caller.id())));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<Void> deleteAlumniExperience(UUID id, UUID experienceId) {
        AuthenticatedUser caller = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        experiences.deleteExperience(id, experienceId, caller.id());
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<RecommendationResponse> recommendCandidate(RecommendationRequest request) {
        AuthenticatedUser caller = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Recommendation r = recommendations.recommander(caller.id(), request.getStudentId(),
            request.getCompanyId(), request.getComments());
        return ResponseEntity.status(HttpStatus.CREATED).body(new RecommendationResponse()
            .id(r.getId()).recommenderId(r.getRecommenderId()).studentId(r.getStudentId())
            .companyId(r.getCompanyId()).comments(r.getComments()).createdAt(r.getCreatedAt()));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<ProfileEntry> addAlumniProfileEntry(UUID id, ProfileEntryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(entries.add(id, request));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<ProfileEntry> updateAlumniProfileEntry(UUID id, UUID entryId, ProfileEntryRequest request) {
        return ResponseEntity.ok(entries.update(id, entryId, request));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<Void> deleteAlumniProfileEntry(UUID id, UUID entryId) {
        entries.delete(id, entryId);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<ProfileFile> addAlumniProfileFile(UUID id, UUID entryId, MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(files.attach(id, entryId, file));
    }

    @Override
    public ResponseEntity<Resource> getAlumniProfileFile(UUID id, UUID fileId) {
        return download(files.attachment(id, fileId));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<Void> deleteAlumniProfileFile(UUID id, UUID fileId) {
        files.deleteAttachment(id, fileId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Resource> getAlumniPhoto(UUID id) {
        return download(files.image(id, Kind.PHOTO));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<Void> uploadAlumniPhoto(UUID id, MultipartFile file) {
        files.replaceImage(id, Kind.PHOTO, file);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<Void> deleteAlumniPhoto(UUID id) {
        files.deleteImage(id, Kind.PHOTO);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Resource> getAlumniBanner(UUID id) {
        return download(files.image(id, Kind.BANNER));
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<Void> uploadAlumniBanner(UUID id, MultipartFile file) {
        files.replaceImage(id, Kind.BANNER, file);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('ALUMNI')")
    public ResponseEntity<Void> deleteAlumniBanner(UUID id) {
        files.deleteImage(id, Kind.BANNER);
        return ResponseEntity.noContent().build();
    }

    /** Donnée personnelle : jamais mise en cache, toujours proposée en téléchargement (le front lit le contenu). */
    private static ResponseEntity<Resource> download(com.uasz.alumni.alumnistudentcompany.model.ProfileFile file) {
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(file.getContentType()))
            .cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(file.getFileName(), StandardCharsets.UTF_8).build().toString())
            .body(new ByteArrayResource(file.getData()));
    }

    private static WorkExperience toDto(Experience e) {
        return new WorkExperience()
            .id(e.getId())
            .companyName(e.getCompanyName())
            .position(e.getPosition())
            .startDate(e.getStartDate())
            .endDate(e.getEndDate())
            .isCurrent(e.isCurrent())
            .description(e.getDescription())
            .employmentType(e.getEmploymentType() == null ? null : EmploymentType.fromValue(e.getEmploymentType()))
            .location(e.getLocation())
            .skills(List.copyOf(e.getSkills()));
    }
}
