package com.codewintage.backend.project;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "active_projects")
public class ActiveProject {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "request_id", nullable = false, unique = true, updatable = false)
    private UUID requestId;
    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;
    @Column(nullable = false, length = 160)
    private String title;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ActiveProject() {}
    public ActiveProject(ProjectRequest request) {
        this.requestId = request.getId();
        this.ownerId = request.getOwnerId();
        this.title = request.getTitle();
        this.createdAt = Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getRequestId() { return requestId; }
    public UUID getOwnerId() { return ownerId; }
    public String getTitle() { return title; }
    public Instant getCreatedAt() { return createdAt; }
}
