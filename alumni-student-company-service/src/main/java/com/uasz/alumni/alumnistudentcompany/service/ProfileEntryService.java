package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.model.ProfileEntry;
import com.uasz.alumni.alumnistudentcompany.repository.ProfileEntryRepository;
import com.uasz.alumni.alumnistudentcompany.repository.ProfileFileRepository;
import com.uasz.alumni.alumnistudentcompany.spi.model.ProfileEntryRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.ProfileFile;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Éléments des sections du profil Alumni (ALUM-323) : ajout, modification, suppression, par le propriétaire. */
@Service
public class ProfileEntryService {

    static final int MAX_PER_SECTION = 100;

    private final ProfileAccess access;
    private final ProfileEntryRepository entries;
    private final ProfileFileRepository files;

    public ProfileEntryService(ProfileAccess access, ProfileEntryRepository entries, ProfileFileRepository files) {
        this.access = access;
        this.entries = entries;
        this.files = files;
    }

    @Transactional
    public com.uasz.alumni.alumnistudentcompany.spi.model.ProfileEntry add(UUID id, ProfileEntryRequest request) {
        Alumni alumni = access.owned(id);
        String section = section(request);
        if (entries.countByAlumniIdAndSection(alumni.getId(), section) >= MAX_PER_SECTION) {
            throw badRequest(MAX_PER_SECTION + " éléments maximum par section");
        }
        return toDto(entries.save(new ProfileEntry(alumni.getId(), section, content(request))), List.of());
    }

    @Transactional
    public com.uasz.alumni.alumnistudentcompany.spi.model.ProfileEntry update(UUID id, UUID entryId,
            ProfileEntryRequest request) {
        Alumni alumni = access.owned(id);
        ProfileEntry entry = find(alumni, entryId);
        // changer de section contournerait la limite par section et les règles des fichiers joints
        if (!entry.getSection().equals(section(request))) {
            throw badRequest("La section d'un élément ne peut pas être modifiée");
        }
        entry.update(entry.getSection(), content(request));
        List<ProfileFile> attached = files.findByAlumniIdOrderByCreatedAtAsc(alumni.getId()).stream()
                .filter(f -> entryId.equals(f.getEntryId())).map(ProfileEntryService::toDto).toList();
        return toDto(entry, attached);
    }

    @Transactional
    public void delete(UUID id, UUID entryId) {
        ProfileEntry entry = find(access.owned(id), entryId);
        files.deleteByEntry(entry.getId());
        entries.delete(entry);
    }

    private ProfileEntry find(Alumni alumni, UUID entryId) {
        return entries.findByIdAndAlumniId(entryId, alumni.getId()).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "ENTRY_NOT_FOUND", "Élément introuvable : " + entryId));
    }

    private static String section(ProfileEntryRequest request) {
        if (request.getSection() == null) {
            throw badRequest("section est obligatoire");
        }
        return request.getSection().getValue();
    }

    private static ProfileEntry.Content content(ProfileEntryRequest r) {
        String title = ProfileInput.text("title", r.getTitle(), 200);
        if (title == null) {
            throw badRequest("title est obligatoire");
        }
        if (r.getStartDate() != null && r.getEndDate() != null && r.getEndDate().isBefore(r.getStartDate())) {
            throw badRequest("La date de fin doit être postérieure ou égale à la date de début");
        }
        return new ProfileEntry.Content(title,
                ProfileInput.text("organization", r.getOrganization(), 200),
                ProfileInput.text("subtitle", r.getSubtitle(), 150),
                r.getStartDate(), r.getEndDate(),
                ProfileInput.text("description", r.getDescription(), 2000),
                ProfileInput.text("activities", r.getActivities(), 1000),
                ProfileInput.url("url", r.getUrl(), 500),
                ProfileInput.url("repositoryUrl", r.getRepositoryUrl(), 500),
                ProfileInput.text("credentialId", r.getCredentialId(), 100),
                Boolean.TRUE.equals(r.getFeatured()),
                ProfileInput.tags(r.getTags()));
    }

    static ProfileFile toDto(ProfileFileRepository.Summary f) {
        return new ProfileFile().id(f.getId()).fileName(f.getFileName()).contentType(f.getContentType())
                .sizeBytes(f.getSizeBytes());
    }

    static com.uasz.alumni.alumnistudentcompany.spi.model.ProfileEntry toDto(ProfileEntry e, List<ProfileFile> files) {
        return new com.uasz.alumni.alumnistudentcompany.spi.model.ProfileEntry()
                .id(e.getId())
                .section(com.uasz.alumni.alumnistudentcompany.spi.model.ProfileSection.fromValue(e.getSection()))
                .title(e.getTitle())
                .organization(e.getOrganization())
                .subtitle(e.getSubtitle())
                .startDate(e.getStartDate())
                .endDate(e.getEndDate())
                .description(e.getDescription())
                .activities(e.getActivities())
                .url(e.getUrl())
                .repositoryUrl(e.getRepositoryUrl())
                .credentialId(e.getCredentialId())
                .featured(e.isFeatured())
                .tags(List.copyOf(e.getTags()))
                .files(files);
    }

    private static ApiException badRequest(String message) {
        return ProfileInput.badRequest(message);
    }
}
