package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.CvFileRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.alumnistudentcompany.security.AuthenticatedUser;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvFile;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** CV importé à proposer sur une fiche (ALUM-323) : seulement si l'appelant a le droit de le lire. */
@Component
public class CvFiles {

    private final CvFileRepository files;
    private final StudentProfileRepository students;
    private final StudentReadAccess readAccess;

    public CvFiles(CvFileRepository files, StudentProfileRepository students, StudentReadAccess readAccess) {
        this.files = files;
        this.students = students;
        this.readAccess = readAccess;
    }

    /** {@code null} sans CV importé, ou si le CV est masqué ou interdit à l'appelant. */
    public CvFile readableBy(UUID ownerUserId, AuthenticatedUser caller) {
        boolean hidden = students.findByUserId(ownerUserId).map(StudentProfileEntity::isCvHidden).orElse(false);
        if (readAccess.cvAccess(ownerUserId, hidden, caller) != StudentReadAccess.CvAccess.ALLOWED) {
            return null;
        }
        return files.findFirstByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerUserId)
                .map(f -> new CvFile().id(f.getId()).fileName(f.getFileName()).sizeBytes(f.getSizeBytes())
                        .createdAt(f.getCreatedAt() == null ? null : f.getCreatedAt().atOffset(ZoneOffset.UTC)))
                .orElse(null);
    }
}
