package com.uasz.alumni.alumnistudentcompany.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Profil Alumni (table alumni_profiles). Nommé Alumni pour ne pas masquer le DTO SPI AlumniProfile. */
@Entity
@Table(name = "alumni_profiles")
public class Alumni {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID userId;

    private String firstName;
    private String lastName;
    private String email;
    private Integer graduationYear;
    private String specialty;
    private String currentCompany;
    private String currentPosition;
    private String linkedinUrl;

    @Column(length = 220)
    private String headline;
    @Column(length = 100)
    private String industry;
    @Column(length = 150)
    private String location;
    @Column(length = 2600)
    private String about;
    @Column(nullable = false, length = 20)
    private String bannerTheme = "UASZ";
    @Column(nullable = false)
    private boolean profileVisible = true;
    @Column(nullable = false)
    private boolean professionalVisible = true;
    @Column(nullable = false)
    private boolean contactVisible = true;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    protected Alumni() {
    }

    public Alumni(UUID userId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.createdAt = OffsetDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /** Profil créé à l'activation du compte (ALUM-83) : identité reprise du compte user-service. */
    public static Alumni provisioned(UUID userId, String firstName, String lastName, String email) {
        Alumni alumni = new Alumni(userId);
        alumni.firstName = firstName;
        alumni.lastName = lastName;
        alumni.email = email;
        return alumni;
    }

    /** Le poste actuel du profil reflète toujours l'expérience marquée isCurrent. */
    public void updateCurrentJob(String company, String position) {
        this.currentCompany = company;
        this.currentPosition = position;
        this.updatedAt = OffsetDateTime.now();
    }

    /** Mise à jour du profil par son propriétaire (champs null = inchangés). */
    public void updateProfile(Integer graduationYear, String specialty, String linkedinUrl) {
        if (graduationYear != null) {
            this.graduationYear = graduationYear;
        }
        if (specialty != null) {
            this.specialty = specialty;
        }
        if (linkedinUrl != null) {
            this.linkedinUrl = linkedinUrl;
        }
        this.updatedAt = OffsetDateTime.now();
    }

    /** En-tête et « À propos » (ALUM-323) : null = inchangé, chaîne vide = effacé. */
    public void describe(String headline, String industry, String location, String about, String bannerTheme) {
        this.headline = headline == null ? this.headline : headline;
        this.industry = industry == null ? this.industry : industry;
        this.location = location == null ? this.location : location;
        this.about = about == null ? this.about : about;
        this.bannerTheme = bannerTheme == null ? this.bannerTheme : bannerTheme;
        this.updatedAt = OffsetDateTime.now();
    }

    /** Visibilités (ALUM-323) : null = inchangé. */
    public void show(Boolean profile, Boolean professional, Boolean contact) {
        this.profileVisible = profile == null ? this.profileVisible : profile;
        this.professionalVisible = professional == null ? this.professionalVisible : professional;
        this.contactVisible = contact == null ? this.contactVisible : contact;
        this.updatedAt = OffsetDateTime.now();
    }

    public String getHeadline() { return headline; }
    public String getIndustry() { return industry; }
    public String getLocation() { return location; }
    public String getAbout() { return about; }
    public String getBannerTheme() { return bannerTheme; }
    public boolean isProfileVisible() { return profileVisible; }
    public boolean isProfessionalVisible() { return professionalVisible; }
    public boolean isContactVisible() { return contactVisible; }
    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public Integer getGraduationYear() { return graduationYear; }
    public String getSpecialty() { return specialty; }
    public String getCurrentCompany() { return currentCompany; }
    public String getCurrentPosition() { return currentPosition; }
    public String getLinkedinUrl() { return linkedinUrl; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
