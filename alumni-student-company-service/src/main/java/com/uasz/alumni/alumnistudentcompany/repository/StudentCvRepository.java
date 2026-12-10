package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.StudentCvEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentCvRepository extends JpaRepository<StudentCvEntity, UUID> {
    /** Les versions du CV d'un profil (une par langue, ALUM-272). */
    List<StudentCvEntity> findByStudentId(UUID studentId);

    Optional<StudentCvEntity> findByStudentIdAndLanguage(UUID studentId, String language);
}
