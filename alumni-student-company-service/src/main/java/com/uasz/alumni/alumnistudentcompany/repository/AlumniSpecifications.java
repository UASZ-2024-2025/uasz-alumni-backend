package com.uasz.alumni.alumnistudentcompany.repository;

import com.uasz.alumni.alumnistudentcompany.model.Alumni;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

public final class AlumniSpecifications {

    private AlumniSpecifications() {
    }

    public static Specification<Alumni> search(String query, Integer graduationYear, String specialty,
                                               boolean includeHidden) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // profil masqué (ALUM-323) : absent de l'annuaire, sauf pour l'administration
            if (!includeHidden) {
                predicates.add(cb.isTrue(root.get("profileVisible")));
            }

            if (query != null && !query.isBlank()) {
                String like = "%" + escape(query.trim().toLowerCase(Locale.ROOT)) + "%";
                Expression<String> fullName = cb.lower(cb.concat(cb.concat(
                        cb.coalesce(root.<String>get("firstName"), ""), " "),
                    cb.coalesce(root.<String>get("lastName"), "")));
                predicates.add(cb.or(
                    cb.like(fullName, like, '\\'),
                    // le poste masqué ne doit pas se retrouver par la recherche
                    cb.and(includeHidden ? cb.conjunction() : cb.isTrue(root.get("professionalVisible")), cb.or(
                        cb.like(cb.lower(cb.coalesce(root.<String>get("currentCompany"), "")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("currentPosition"), "")), like, '\\')))));
            }
            if (graduationYear != null) {
                predicates.add(cb.equal(root.get("graduationYear"), graduationYear));
            }
            if (specialty != null && !specialty.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.<String>get("specialty")),
                    specialty.trim().toLowerCase(Locale.ROOT)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Diplômés pour le rapport d'insertion (ALUM-183) : année de diplôme et spécialité renseignées, année facultative.
     * Le filtre de spécialité n'est pas exprimé ici : il demande de réduire les espaces multiples, ce que SQL ne fait
     * pas de façon portable ; {@code AlumniEmploymentService} l'applique avec la même normalisation que le
     * regroupement d'analytics-matching-service.
     */
    public static Specification<Alumni> graduates(Integer graduationYear) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNotNull(root.get("graduationYear")));
            predicates.add(cb.isNotNull(root.get("specialty")));
            predicates.add(cb.notEqual(cb.lower(cb.trim(root.<String>get("specialty"))), ""));
            if (graduationYear != null) {
                predicates.add(cb.equal(root.get("graduationYear"), graduationYear));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
