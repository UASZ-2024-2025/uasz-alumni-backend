package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.ProfileEntry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileEntryRepository extends JpaRepository<ProfileEntry, UUID> {
    List<ProfileEntry> findByAlumniIdOrderByCreatedAtAsc(UUID alumniId);

    Optional<ProfileEntry> findByIdAndAlumniId(UUID id, UUID alumniId);

    long countByAlumniIdAndSection(UUID alumniId, String section);
}
