package com.uasz.alumni.alumnistudentcompany.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * CV importé au format PDF (ALUM-273). Jamais modifié : un nouvel envoi crée un nouveau fichier, et une
 * candidature garde celui qu'elle a joint ({@code cvFileId} du job-offer-service).
 */
@Entity
@Table(name = "cv_files")
public class CvFileEntity {

    /** 5 Mo. */
    public static final long MAX_BYTES = 5L * 1024 * 1024;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(name = "file_name", nullable = false, updatable = false)
    private String fileName;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "data", nullable = false, updatable = false, columnDefinition = "bytea")
    private byte[] data;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Retiré par son auteur : plus proposé, mais lisible par les candidatures qui l'ont joint. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected CvFileEntity() {
        // requis par JPA
    }

    public CvFileEntity(UUID ownerUserId, String fileName, byte[] data) {
        this.ownerUserId = ownerUserId;
        this.fileName = fileName;
        this.data = data;
        this.sizeBytes = data.length;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public boolean isDeleted() { return deletedAt != null; }
    public UUID getOwnerUserId() { return ownerUserId; }
    public String getFileName() { return fileName; }
    public long getSizeBytes() { return sizeBytes; }
    public byte[] getData() { return data; }
    public Instant getCreatedAt() { return createdAt; }
}
