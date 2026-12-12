package com.uasz.alumni.alumnistudentcompany.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Photo, bannière ou pièce jointe d'un profil Alumni (ALUM-323). */
@Entity
@Table(name = "alumni_profile_files")
public class ProfileFile {

    public enum Kind { PHOTO, BANNER, ATTACHMENT }

    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID alumniId;
    private UUID entryId;
    @Column(nullable = false, length = 20)
    private String kind;
    @Column(nullable = false)
    private String fileName;
    @Column(nullable = false, length = 100)
    private String contentType;
    @Column(nullable = false)
    private long sizeBytes;
    @Column(nullable = false, updatable = false, columnDefinition = "bytea")
    private byte[] data;
    @Column(nullable = false)
    private OffsetDateTime createdAt;

    protected ProfileFile() {
    }

    public ProfileFile(UUID alumniId, UUID entryId, Kind kind, String fileName, String contentType, byte[] data) {
        this.id = UUID.randomUUID();
        this.alumniId = alumniId;
        this.entryId = entryId;
        this.kind = kind.name();
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = data.length;
        this.data = data;
        this.createdAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getAlumniId() { return alumniId; }
    public UUID getEntryId() { return entryId; }
    public String getKind() { return kind; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public byte[] getData() { return data; }
}
