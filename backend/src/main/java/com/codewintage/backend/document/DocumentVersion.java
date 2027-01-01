package com.codewintage.backend.document;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="project_document_versions")
public class DocumentVersion {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="series_id",nullable=false,updatable=false) private UUID seriesId;
    @Column(nullable=false,updatable=false) private int revision;
    @Column(nullable=false,length=180) private String filename;
    @Column(name="media_type",nullable=false,length=50) private String mediaType;
    @Column(name="size_bytes",nullable=false) private long sizeBytes;
    @Column(nullable=false,length=64) private String sha256;
    @Column(name="uploaded_by",nullable=false,updatable=false) private UUID uploadedBy;
    @Column(name="uploaded_at",nullable=false,updatable=false) private Instant uploadedAt;
    @Column(name="acknowledged_at") private Instant acknowledgedAt;
    @Column(length=1000) private String feedback;
    protected DocumentVersion(){}
    DocumentVersion(UUID seriesId,int revision,String filename,String mediaType,long size,String sha,UUID uploader){
        this.seriesId=seriesId;this.revision=revision;this.filename=filename;this.mediaType=mediaType;sizeBytes=size;sha256=sha;uploadedBy=uploader;uploadedAt=Instant.now();
    }
    void acknowledge(String notes){ acknowledgedAt=Instant.now();feedback=notes==null||notes.isBlank()?null:notes.strip(); }
    public UUID getId(){return id;}
    public UUID getSeriesId(){return seriesId;}
    public int getRevision(){return revision;}
    public String getFilename(){return filename;}
    public String getMediaType(){return mediaType;}
    public long getSizeBytes(){return sizeBytes;}
    public String getSha256(){return sha256;}
    public Instant getUploadedAt(){return uploadedAt;}
    public Instant getAcknowledgedAt(){return acknowledgedAt;}
    public String getFeedback(){return feedback;}
}
