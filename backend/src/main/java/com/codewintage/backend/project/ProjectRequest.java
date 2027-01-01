package com.codewintage.backend.project;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "project_requests")
public class ProjectRequest {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;
    @Column(nullable = false, length = 160)
    private String title;
    @Column(nullable = false, length = 4000)
    private String description;
    @Column(name = "budget_inr")
    private Long budgetInr;
    @Column(name = "target_date")
    private LocalDate targetDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status;
    @Column(name = "review_notes", length = 1000)
    private String reviewNotes;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Version
    private long version;

    protected ProjectRequest() {}

    public ProjectRequest(UUID ownerId, String title, String description, Long budgetInr, LocalDate targetDate) {
        this.ownerId = ownerId;
        this.title = title.strip();
        this.description = description.strip();
        this.budgetInr = budgetInr;
        this.targetDate = targetDate;
        this.status = RequestStatus.SUBMITTED;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void review(RequestStatus next, String notes) {
        this.status = next;
        this.reviewNotes = notes == null || notes.isBlank() ? null : notes.strip();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Long getBudgetInr() { return budgetInr; }
    public LocalDate getTargetDate() { return targetDate; }
    public RequestStatus getStatus() { return status; }
    public String getReviewNotes() { return reviewNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
