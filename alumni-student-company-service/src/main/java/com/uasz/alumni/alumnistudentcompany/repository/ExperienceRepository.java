package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.Experience;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExperienceRepository extends JpaRepository<Experience, UUID> {

    /** Parcours du plus récent au plus ancien. */
    List<Experience> findByAlumniIdOrderByStartDateDesc(UUID alumniId);

    List<Experience> findByAlumniIdAndCurrentTrue(UUID alumniId);

    Optional<Experience> findByIdAndAlumniId(UUID id, UUID alumniId);

    /** Expériences de plusieurs Alumni en une requête (rapport d'insertion, ALUM-183). */
    List<Experience> findByAlumniIdIn(Collection<UUID> alumniIds);
}
