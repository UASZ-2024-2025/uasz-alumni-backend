package com.uasz.alumni.user.model;

import com.uasz.alumni.user.spi.model.Gender;
import com.uasz.alumni.user.spi.model.RoleName;
import com.uasz.alumni.user.spi.model.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Compte utilisateur. Nommé {@code UserAccount} pour ne pas être confondu avec
 * le modèle d'API {@code User} généré depuis le contrat.
 */
@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoleName role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status;

    @Column(length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    /** Fiche entreprise rattachée (comptes ENTREPRISE) : référence vers alumni-student-company-service (ALUM-168). */
    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "account_exists_mail_at")
    private Instant accountExistsMailAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserAccount() {
        // requis par JPA
    }

    public UserAccount(String email, String passwordHash, String firstName, String lastName,
                       RoleName role, UserStatus status) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.firstName = firstName;
        this.lastName = lastName;
        this.role = role;
        this.status = status;
    }

    /** Variante avec horodatage fourni (horloge injectée, tests déterministes). */
    public UserAccount(String email, String passwordHash, String firstName, String lastName,
                       RoleName role, UserStatus status, Instant createdAt) {
        this(email, passwordHash, firstName, lastName, role, status);
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Active le compte après confirmation de l'adresse email (ou définition du mot de passe par lien). */
    public void activate(Instant verifiedAt) {
        this.status = UserStatus.ACTIF;
        this.emailVerifiedAt = verifiedAt;
    }

    /** Adresse confirmée sans activer le compte : il attend la validation d'un administrateur (ALUM-271). */
    public void verifyEmail(Instant verifiedAt) {
        this.emailVerifiedAt = verifiedAt;
    }

    /**
     * Réserve l'envoi de l'email « compte existant » : au plus un par période, pour qu'une inscription en boucle
     * avec cette adresse n'inonde pas son titulaire (ALUM-271). Renvoie false si un email est parti trop récemment.
     */
    public boolean claimAccountExistsMail(Instant now, Duration minInterval) {
        if (accountExistsMailAt != null && accountExistsMailAt.plus(minInterval).isAfter(now)) {
            return false;
        }
        this.accountExistsMailAt = now;
        return true;
    }

    /** Adresse confirmée, compte encore EN_ATTENTE : seul un administrateur peut l'activer. */
    public boolean isAwaitingApproval() {
        return status == UserStatus.EN_ATTENTE && emailVerifiedAt != null;
    }

    public void changeStatus(UserStatus newStatus) {
        this.status = newStatus;
    }

    public void changePasswordHash(String newHash) {
        this.passwordHash = newHash;
    }

    public void changeEmail(String newEmail) {
        this.email = newEmail;
    }

    /** Rattache le compte à sa fiche entreprise. */
    public void attachToCompany(UUID companyId) {
        this.companyId = companyId;
    }

    /** Mise à jour partielle : un argument null laisse la valeur inchangée ; un téléphone vide l'efface. */
    public void updateProfile(String firstName, String lastName, String phone, Gender gender, LocalDate birthDate) {
        if (firstName != null) {
            this.firstName = firstName;
        }
        if (lastName != null) {
            this.lastName = lastName;
        }
        if (phone != null) {
            this.phone = phone.isEmpty() ? null : phone;
        }
        if (gender != null) {
            this.gender = gender;
        }
        if (birthDate != null) {
            this.birthDate = birthDate;
        }
    }

    // ───── verrouillage après échecs de connexion ─────

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public void registerFailedLogin(int maxAttempts, Duration lockDuration, Instant now) {
        failedLoginAttempts++;
        if (failedLoginAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockDuration);
            failedLoginAttempts = 0;
        }
    }

    public void registerSuccessfulLogin(Instant now) {
        failedLoginAttempts = 0;
        lockedUntil = null;
        lastLoginAt = now;
    }

    public void clearLock() {
        failedLoginAttempts = 0;
        lockedUntil = null;
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public RoleName getRole() { return role; }
    public UserStatus getStatus() { return status; }
    public String getPhone() { return phone; }
    public Gender getGender() { return gender; }
    public LocalDate getBirthDate() { return birthDate; }

    public UUID getCompanyId() { return companyId; }

    public int getFailedLoginAttempts() { return failedLoginAttempts; }
    public Instant getLockedUntil() { return lockedUntil; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
