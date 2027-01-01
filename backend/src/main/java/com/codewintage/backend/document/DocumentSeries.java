package com.codewintage.backend.document;
import com.codewintage.backend.project.ActiveProject;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="project_document_series")
public class DocumentSeries {
    public enum Kind { CONTRACT, DELIVERABLE }
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="project_id",nullable=false,updatable=false) private UUID projectId;
    @Column(name="owner_id",nullable=false,updatable=false) private UUID ownerId;
    @Column(nullable=false,length=160) private String title;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Kind kind;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    protected DocumentSeries() {}
    DocumentSeries(ActiveProject p,String title,Kind kind) { projectId=p.getId();ownerId=p.getOwnerId();this.title=title.strip();this.kind=kind;createdAt=Instant.now(); }
    public UUID getId(){return id;}
    public UUID getProjectId(){return projectId;}
    public UUID getOwnerId(){return ownerId;}
    public String getTitle(){return title;}
    public Kind getKind(){return kind;}
    public Instant getCreatedAt(){return createdAt;}
}
