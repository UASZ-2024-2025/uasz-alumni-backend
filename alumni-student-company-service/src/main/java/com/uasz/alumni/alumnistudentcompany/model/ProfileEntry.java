package com.uasz.alumni.alumnistudentcompany.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

/** Élément d'une section du profil Alumni (ALUM-323) : formation, compétence, certification, projet… */
@Entity
@Table(name = "alumni_profile_entries")
public class ProfileEntry {

    /** Champs saisis ; {@code null} = non renseigné. */
    public record Content(String title, String organization, String subtitle, LocalDate startDate, LocalDate endDate,
                          String description, String activities, String url, String repositoryUrl,
                          String credentialId, boolean featured, List<String> tags) {
    }

    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID alumniId;
    @Column(nullable = false, length = 20)
    private String section;
    @Column(nullable = false, length = 200)
    private String title;
    @Column(length = 200)
    private String organization;
    @Column(length = 150)
    private String subtitle;
    private LocalDate startDate;
    private LocalDate endDate;
    @Column(length = 2000)
    private String description;
    @Column(length = 1000)
    private String activities;
    @Column(length = 500)
    private String url;
    @Column(length = 500)
    private String repositoryUrl;
    @Column(length = 100)
    private String credentialId;
    @Column(nullable = false)
    private boolean featured;
    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "alumni_profile_entry_tags", joinColumns = @JoinColumn(name = "entry_id"))
    @Column(name = "tag", nullable = false, length = 60)
    @BatchSize(size = 100)
    private List<String> tags = new ArrayList<>();

    protected ProfileEntry() {
    }

    public ProfileEntry(UUID alumniId, String section, Content content) {
        this.id = UUID.randomUUID();
        this.alumniId = alumniId;
        this.createdAt = OffsetDateTime.now();
        update(section, content);
    }

    public void update(String section, Content c) {
        this.section = section;
        this.title = c.title();
        this.organization = c.organization();
        this.subtitle = c.subtitle();
        this.startDate = c.startDate();
        this.endDate = c.endDate();
        this.description = c.description();
        this.activities = c.activities();
        this.url = c.url();
        this.repositoryUrl = c.repositoryUrl();
        this.credentialId = c.credentialId();
        this.featured = c.featured();
        this.tags.clear();
        this.tags.addAll(c.tags());
    }

    public UUID getId() { return id; }
    public UUID getAlumniId() { return alumniId; }
    public String getSection() { return section; }
    public String getTitle() { return title; }
    public String getOrganization() { return organization; }
    public String getSubtitle() { return subtitle; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getDescription() { return description; }
    public String getActivities() { return activities; }
    public String getUrl() { return url; }
    public String getRepositoryUrl() { return repositoryUrl; }
    public String getCredentialId() { return credentialId; }
    public boolean isFeatured() { return featured; }
    public List<String> getTags() { return tags; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
