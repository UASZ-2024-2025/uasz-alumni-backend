package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.ProfileFile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProfileFileRepository extends JpaRepository<ProfileFile, UUID> {

    /** Description d'un fichier, sans son contenu. */
    interface Summary {
        UUID getId();

        UUID getEntryId();

        String getKind();

        String getFileName();

        String getContentType();

        long getSizeBytes();
    }

    List<Summary> findByAlumniIdOrderByCreatedAtAsc(UUID alumniId);

    Optional<ProfileFile> findByIdAndAlumniId(UUID id, UUID alumniId);

    Optional<ProfileFile> findFirstByAlumniIdAndKind(UUID alumniId, String kind);

    long countByEntryId(UUID entryId);

    @Modifying
    @Query("delete from ProfileFile f where f.entryId = :entryId")
    void deleteByEntry(UUID entryId);

    @Modifying
    @Query("delete from ProfileFile f where f.alumniId = :alumniId and f.kind = :kind")
    void deleteByKind(UUID alumniId, String kind);
}
