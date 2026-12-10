package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.CvFileEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CvFileRepository extends JpaRepository<CvFileEntity, UUID> {
    /** Dernier CV importé par un compte. */
    Optional<CvFileEntity> findFirstByOwnerUserIdOrderByCreatedAtDesc(UUID ownerUserId);
}
