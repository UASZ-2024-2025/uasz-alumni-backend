package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import com.uasz.alumni.alumnistudentcompany.model.ProfileFile;
import com.uasz.alumni.alumnistudentcompany.model.ProfileFile.Kind;
import com.uasz.alumni.alumnistudentcompany.repository.ProfileEntryRepository;
import com.uasz.alumni.alumnistudentcompany.repository.ProfileFileRepository;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Photo, bannière et pièces jointes du profil Alumni (ALUM-323). Le format est vérifié sur les premiers octets,
 * jamais sur le nom ni sur le type annoncé.
 */
@Service
public class ProfileFileService {

    static final long MAX_PHOTO = 2L * 1024 * 1024;
    static final long MAX_BANNER = 4L * 1024 * 1024;
    static final long MAX_ATTACHMENT = 5L * 1024 * 1024;
    static final int MAX_ATTACHMENTS = 5;
    private static final Set<String> ATTACHABLE = Set.of("CERTIFICATION", "PROJECT");

    private final ProfileAccess access;
    private final ProfileEntryRepository entries;
    private final ProfileFileRepository files;

    public ProfileFileService(ProfileAccess access, ProfileEntryRepository entries, ProfileFileRepository files) {
        this.access = access;
        this.entries = entries;
        this.files = files;
    }

    /** Photo ou bannière : visible comme le profil lui-même. */
    @Transactional(readOnly = true)
    public ProfileFile image(UUID id, Kind kind) {
        Alumni alumni = access.readable(id);
        return files.findFirstByAlumniIdAndKind(alumni.getId(), kind.name()).orElseThrow(ProfileFileService::notFound);
    }

    @Transactional
    public void replaceImage(UUID id, Kind kind, MultipartFile file) {
        Alumni alumni = access.owned(id);
        byte[] data = read(file, kind == Kind.PHOTO ? MAX_PHOTO : MAX_BANNER);
        String type = StudentCvPhotoService.detectContentType(data);
        if (type == null) {
            throw badRequest("INVALID_PHOTO_FORMAT", "Format non accepté : l'image doit être en JPEG ou PNG");
        }
        files.deleteByKind(alumni.getId(), kind.name());
        files.save(new ProfileFile(alumni.getId(), null, kind, kind.name().toLowerCase(java.util.Locale.ROOT), type, data));
    }

    @Transactional
    public void deleteImage(UUID id, Kind kind) {
        files.deleteByKind(access.owned(id).getId(), kind.name());
    }

    @Transactional
    public com.uasz.alumni.alumnistudentcompany.spi.model.ProfileFile attach(UUID id, UUID entryId,
            MultipartFile file) {
        Alumni alumni = access.owned(id);
        String section = entries.findByIdAndAlumniId(entryId, alumni.getId())
                .orElseThrow(ProfileFileService::notFound).getSection();
        if (!ATTACHABLE.contains(section)) {
            throw badRequest("VALIDATION_ERROR", "Seuls les certifications et les projets acceptent des fichiers");
        }
        if (files.countByEntryId(entryId) >= MAX_ATTACHMENTS) {
            throw badRequest("VALIDATION_ERROR", MAX_ATTACHMENTS + " fichiers maximum par élément");
        }
        byte[] data = read(file, MAX_ATTACHMENT);
        String type = CvFileService.isPdf(data) ? MediaType.APPLICATION_PDF_VALUE
                : StudentCvPhotoService.detectContentType(data);
        if (type == null) {
            throw badRequest("INVALID_FILE_FORMAT", "Format non accepté : PDF, JPEG ou PNG");
        }
        ProfileFile saved = files.save(new ProfileFile(alumni.getId(), entryId, Kind.ATTACHMENT,
                CvFileService.fileName(file.getOriginalFilename()), type, data));
        return new com.uasz.alumni.alumnistudentcompany.spi.model.ProfileFile().id(saved.getId())
                .fileName(saved.getFileName()).contentType(type).sizeBytes(saved.getSizeBytes());
    }

    /** Pièce jointe : visible comme les informations professionnelles. */
    @Transactional(readOnly = true)
    public ProfileFile attachment(UUID id, UUID fileId) {
        Alumni alumni = access.readable(id);
        if (!access.showsProfessional(alumni)) {
            throw notFound();
        }
        return ownFile(alumni, fileId);
    }

    @Transactional
    public void deleteAttachment(UUID id, UUID fileId) {
        files.delete(ownFile(access.owned(id), fileId));
    }

    private ProfileFile ownFile(Alumni alumni, UUID fileId) {
        return files.findByIdAndAlumniId(fileId, alumni.getId())
                .filter(f -> Kind.ATTACHMENT.name().equals(f.getKind()))
                .orElseThrow(ProfileFileService::notFound);
    }

    private static byte[] read(MultipartFile file, long max) {
        if (file == null || file.isEmpty()) {
            throw badRequest("INVALID_FILE_FORMAT", "Aucun fichier reçu");
        }
        if (file.getSize() > max) {
            throw badRequest("FILE_TOO_LARGE", "Le fichier dépasse " + max / (1024 * 1024) + " Mo");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw badRequest("INVALID_FILE_FORMAT", "Impossible de lire le fichier envoyé");
        }
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Fichier introuvable");
    }

    private static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
