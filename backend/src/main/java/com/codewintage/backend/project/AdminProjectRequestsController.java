package com.codewintage.backend.project;

import com.codewintage.backend.account.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/project-requests")
public class AdminProjectRequestsController {
    private final ProjectRequestService requests;
    private final AccountRepository accounts;
    private final ActiveProjectRepository projects;
    public AdminProjectRequestsController(ProjectRequestService requests, AccountRepository accounts, ActiveProjectRepository projects) {
        this.requests = requests;
        this.accounts = accounts;
        this.projects = projects;
    }

    public record AdminRequestView(ProjectRequestView request, AccountView owner, UUID projectId) {}

    public record ReviewRequest(@NotNull RequestStatus status, @Size(max=1000) String reviewNotes) {}

    @GetMapping
    public Page<AdminRequestView> list(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) {
        var result = requests.listAll(page, size);
        var owners = accounts.findAllById(result.getContent().stream().map(ProjectRequestView::ownerId).toList())
            .stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        var started = projects.findByRequestIdIn(result.getContent().stream().map(ProjectRequestView::id).toList())
            .stream().collect(Collectors.toMap(ActiveProject::getRequestId, ActiveProject::getId));
        return result.map(request -> new AdminRequestView(request, AccountView.from(owners.get(request.ownerId())), started.get(request.id())));
    }

    @PostMapping("/{id}/review")
    public ProjectRequestView review(@PathVariable UUID id, @Valid @RequestBody ReviewRequest input) {
        return requests.review(id, input.status(), input.reviewNotes());
    }
}
