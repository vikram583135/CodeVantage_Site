package com.codewintage.backend.project;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/project-requests")
public class AdminProjectRequestsController {
    private final ProjectRequestService requests;
    public AdminProjectRequestsController(ProjectRequestService requests) { this.requests = requests; }

    public record ReviewRequest(@NotNull RequestStatus status, @Size(max=1000) String reviewNotes) {}

    @GetMapping
    public Page<ProjectRequestView> list(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) {
        return requests.listAll(page, size);
    }

    @PostMapping("/{id}/review")
    public ProjectRequestView review(@PathVariable UUID id, @Valid @RequestBody ReviewRequest input) {
        return requests.review(id, input.status(), input.reviewNotes());
    }
}
