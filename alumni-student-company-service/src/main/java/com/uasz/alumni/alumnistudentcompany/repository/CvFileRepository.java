package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.CvFileEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CvFileRepository extends JpaRepository<CvFileEntity, UUID> {
    /** Dernier CV importé par un compte, hors CV retirés. */
    Optional<CvFileEntity> findFirstByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID ownerUserId);

    /** Retire tous les CV du compte : sinon un envoi plus ancien réapparaîtrait. */
    @Modifying
    @Query("update CvFileEntity f set f.deletedAt = instant where f.ownerUserId = :owner and f.deletedAt is null")
    void retireAll(@Param("owner") UUID owner);
}
