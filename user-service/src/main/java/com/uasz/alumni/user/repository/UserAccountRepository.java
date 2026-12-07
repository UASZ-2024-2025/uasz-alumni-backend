package com.uasz.alumni.user.repository;

import com.uasz.alumni.user.model.UserAccount;
import com.uasz.alumni.user.spi.model.RoleName;
import com.uasz.alumni.user.spi.model.UserStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    /** L'email est toujours stocké en minuscules : voir {@code TextUtils.normalizeEmail}. */
    boolean existsByEmail(String email);

    Optional<UserAccount> findByEmail(String email);

    long countByRoleAndStatus(RoleName role, UserStatus status);

    Page<UserAccount> findByRole(RoleName role, Pageable pageable);

    Page<UserAccount> findByStatus(UserStatus status, Pageable pageable);

    Page<UserAccount> findByRoleAndStatus(RoleName role, UserStatus status, Pageable pageable);

    /** Recherche par nom, prénom, « prénom nom » ou email ({@code pattern} déjà en minuscules, avec %), ALUM-271. */
    @org.springframework.data.jpa.repository.Query("""
            select u from UserAccount u
            where (:role is null or u.role = :role)
              and (:status is null or u.status = :status)
              and (lower(u.firstName) like :pattern or lower(u.lastName) like :pattern
                   or lower(u.email) like :pattern or lower(concat(u.firstName, ' ', u.lastName)) like :pattern)
            """)
    Page<UserAccount> search(@org.springframework.data.repository.query.Param("role") RoleName role,
                             @org.springframework.data.repository.query.Param("status") UserStatus status,
                             @org.springframework.data.repository.query.Param("pattern") String pattern,
                             Pageable pageable);

    /**
     * Réserve l'envoi de l'email « compte existant » en une seule requête : deux inscriptions simultanées avec la
     * même adresse ne peuvent pas toutes deux obtenir 1 (ALUM-271). Renvoie le nombre de lignes modifiées (0 ou 1).
     */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("""
            update UserAccount u set u.accountExistsMailAt = :now
            where u.email = :email and (u.accountExistsMailAt is null or u.accountExistsMailAt <= :notAfter)
            """)
    int claimAccountExistsMail(@org.springframework.data.repository.query.Param("email") String email,
                               @org.springframework.data.repository.query.Param("now") java.time.Instant now,
                               @org.springframework.data.repository.query.Param("notAfter") java.time.Instant notAfter);
}
