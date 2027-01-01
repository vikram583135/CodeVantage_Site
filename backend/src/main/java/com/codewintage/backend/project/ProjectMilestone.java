package com.codewintage.backend.project;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "project_milestones")
public class ProjectMilestone {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;
    @Column(nullable = false, length = 160)
    private String title;
    @Column(length = 2000)
    private String description;
    @Column(name = "target_date")
    private LocalDate targetDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MilestoneStatus status;
    @Column(name = "update_notes", length = 1000)
    private String updateNotes;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Version
    private long version;

    protected ProjectMilestone() {}

    public ProjectMilestone(UUID projectId, String title, String description, LocalDate targetDate) {
        this.projectId = projectId;
        this.title = title.strip();
        this.description = description == null || description.isBlank() ? null : description.strip();
        this.targetDate = targetDate;
        this.status = MilestoneStatus.TODO;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void advance(MilestoneStatus next, String notes) {
        this.status = next;
        this.updateNotes = notes == null || notes.isBlank() ? null : notes.strip();
        this.updatedAt = Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getProjectId() { return projectId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public LocalDate getTargetDate() { return targetDate; }
    public MilestoneStatus getStatus() { return status; }
    public String getUpdateNotes() { return updateNotes; }
    public Instant getUpdatedAt() { return updatedAt; }
}
