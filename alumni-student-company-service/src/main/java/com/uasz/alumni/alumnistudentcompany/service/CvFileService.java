package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import com.uasz.alumni.alumnistudentcompany.model.CvFileEntity;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.CvFileRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.security.CurrentUserProvider;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * CV importés au format PDF (ALUM-273). Seuls les étudiants et les Alumni en importent, pour eux-mêmes. Le
 * fichier est vérifié sur son contenu (signature {@code %PDF-}), pas sur son nom ni sur le type annoncé.
 * Lecture : mêmes règles que le CV de la plateforme ({@link StudentReadAccess}), y compris le CV caché (ALUM-275).
 */
@Service
public class CvFileService {

    private static final Set<String> UPLOADER_ROLES = Set.of("ETUDIANT", "ALUMNI");
    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_NAME_LENGTH = 255;

    private final CvFileRepository files;
    private final StudentProfileRepository students;
    private final CurrentUserProvider currentUserProvider;
    private final StudentReadAccess readAccess;

    public CvFileService(CvFileRepository files, StudentProfileRepository students,
            CurrentUserProvider currentUserProvider, StudentReadAccess readAccess) {
        this.files = files;
        this.students = students;
        this.currentUserProvider = currentUserProvider;
        this.readAccess = readAccess;
    }

    @Transactional
    public CvFile upload(MultipartFile file) {
        AuthenticatedUser user = currentUserProvider.require();
        if (!UPLOADER_ROLES.contains(user.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seuls les étudiants et les Alumni importent un CV");
        }
        if (file == null || file.isEmpty()) {
            throw badRequest("INVALID_CV_FORMAT", "Aucun fichier reçu : choisissez votre CV au format PDF");
        }
        if (file.getSize() > CvFileEntity.MAX_BYTES) {
            throw badRequest("CV_FILE_TOO_LARGE", "Le CV dépasse 5 Mo");
        }
        byte[] data = read(file);
        if (!isPdf(data)) {
            throw badRequest("INVALID_CV_FORMAT", "Format non accepté : le CV doit être un fichier PDF");
        }
        return toDto(files.save(new CvFileEntity(user.id(), fileName(file.getOriginalFilename()), data)));
    }

    @Transactional(readOnly = true)
    public CvFile mine() {
        return files.findFirstByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(currentUserProvider.require().id())
                .map(CvFileService::toDto)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CV_FILE_NOT_FOUND",
                        "Vous n'avez pas encore importé de CV"));
    }

    /** Sans CV importé, ne fait rien. */
    @Transactional
    public void deleteMine() {
        files.retireAll(currentUserProvider.require().id());
    }

    @Transactional(readOnly = true)
    public CvFileEntity get(UUID id) {
        CvFileEntity file = files.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "CV_FILE_NOT_FOUND", "CV importé introuvable : " + id));
        boolean hidden = students.findByUserId(file.getOwnerUserId())
                .map(StudentProfileEntity::isCvHidden).orElse(false);
        AuthenticatedUser user = currentUserProvider.require();
        readAccess.require(readAccess.cvAccess(file.getOwnerUserId(), hidden, user));
        // retiré : il ne reste lisible que par son auteur, l'administration et les entreprises (candidatures reçues)
        if (file.isDeleted() && !user.id().equals(file.getOwnerUserId())
                && !StudentReadAccess.ADMIN.equals(user.role()) && !"ENTREPRISE".equals(user.role())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CV_FILE_NOT_FOUND", "CV importé introuvable : " + id);
        }
        return file;
    }

    static boolean isPdf(byte[] data) {
        if (data.length < PDF_SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < PDF_SIGNATURE.length; i++) {
            if (data[i] != PDF_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    /** Nom affiché au recruteur : sans chemin, borné, « CV.pdf » à défaut. */
    static String fileName(String original) {
        if (original == null || original.isBlank()) {
            return "CV.pdf";
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).strip();
        if (name.isEmpty()) {
            return "CV.pdf";
        }
        return name.length() > MAX_NAME_LENGTH ? name.substring(name.length() - MAX_NAME_LENGTH) : name;
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw badRequest("INVALID_CV_FORMAT", "Impossible de lire le fichier envoyé");
        }
    }

    private static CvFile toDto(CvFileEntity file) {
        return new CvFile()
                .id(file.getId())
                .fileName(file.getFileName())
                .sizeBytes(file.getSizeBytes())
                .createdAt(file.getCreatedAt() == null ? null : file.getCreatedAt().atOffset(ZoneOffset.UTC));
    }

    private static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
