package com.codewintage.backend.project;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ProjectRequestView(UUID id, UUID ownerId, String title, String description,
    Long budgetInr, LocalDate targetDate, RequestStatus status, String reviewNotes,
    Instant createdAt, Instant updatedAt) {
    public static ProjectRequestView from(ProjectRequest r) {
        return new ProjectRequestView(r.getId(), r.getOwnerId(), r.getTitle(), r.getDescription(),
            r.getBudgetInr(), r.getTargetDate(), r.getStatus(), r.getReviewNotes(), r.getCreatedAt(), r.getUpdatedAt());
    }
}
