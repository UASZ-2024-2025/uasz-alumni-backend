package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.Recommendation;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendationRepository extends JpaRepository<Recommendation, UUID> {

    /** Recommandations reçues par une entreprise, de la plus récente à la plus ancienne (ALUM-271). */
    List<Recommendation> findByCompanyIdOrderByCreatedAtDesc(UUID companyId);
}
