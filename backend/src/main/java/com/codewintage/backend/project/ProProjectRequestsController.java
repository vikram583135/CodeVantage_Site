package com.codewintage.backend.project;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pro/project-requests")
public class ProProjectRequestsController {
    private final ProjectRequestService requests;
    public ProProjectRequestsController(ProjectRequestService requests) { this.requests = requests; }

    public record SubmitRequest(@NotBlank @Size(max=160) String title,
        @NotBlank @Size(max=4000) String description,
        @Positive @Max(1000000000) Long budgetInr, @FutureOrPresent LocalDate targetDate) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectRequestView submit(Authentication auth, @Valid @RequestBody SubmitRequest input) {
        return requests.submit(auth.getName(), input.title(), input.description(), input.budgetInr(), input.targetDate());
    }

    @GetMapping
    public Page<ProjectRequestView> list(Authentication auth, @RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) {
        return requests.listOwn(auth.getName(), page, size);
    }

    @GetMapping("/{id}")
    public ProjectRequestView get(Authentication auth, @PathVariable UUID id) {
        return requests.getOwn(auth.getName(), id);
    }
}
