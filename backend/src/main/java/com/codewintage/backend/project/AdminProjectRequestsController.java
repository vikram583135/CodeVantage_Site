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
    public AdminProjectRequestsController(ProjectRequestService requests, AccountRepository accounts) {
        this.requests = requests;
        this.accounts = accounts;
    }

    public record AdminRequestView(ProjectRequestView request, AccountView owner) {}

    public record ReviewRequest(@NotNull RequestStatus status, @Size(max=1000) String reviewNotes) {}

    @GetMapping
    public Page<AdminRequestView> list(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) {
        var result = requests.listAll(page, size);
        var owners = accounts.findAllById(result.getContent().stream().map(ProjectRequestView::ownerId).toList())
            .stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        return result.map(request -> new AdminRequestView(request, AccountView.from(owners.get(request.ownerId()))));
    }

    @PostMapping("/{id}/review")
    public ProjectRequestView review(@PathVariable UUID id, @Valid @RequestBody ReviewRequest input) {
        return requests.review(id, input.status(), input.reviewNotes());
    }
}
