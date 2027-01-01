package com.codewintage.backend.project;

import com.codewintage.backend.account.*;
import com.codewintage.backend.project.ActiveProjectService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ActiveProjectController {
    private final ActiveProjectService projects;
    private final AccountRepository accounts;

    public ActiveProjectController(ActiveProjectService projects, AccountRepository accounts) {
        this.projects = projects;
        this.accounts = accounts;
    }

    public record AdminProjectView(ProjectView project, AccountView owner) {}
    public record NewMilestone(@NotBlank @Size(max=160) String title,
        @Size(max=2000) String description, @FutureOrPresent LocalDate targetDate) {}
    public record MilestoneUpdate(@NotNull MilestoneStatus status, @Size(max=1000) String updateNotes) {}

    @PostMapping("/admin/project-requests/{id}/start-project")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectView startProject(@PathVariable UUID id) { return projects.start(id); }

    @GetMapping("/admin/projects")
    public Page<AdminProjectView> adminList(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        var result = projects.all(page, size);
        var owners = accounts.findAllById(result.getContent().stream().map(ProjectView::ownerId).toList())
            .stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        return result.map(project -> new AdminProjectView(project, AccountView.from(owners.get(project.ownerId()))));
    }

    @PostMapping("/admin/projects/{id}/milestones")
    @ResponseStatus(HttpStatus.CREATED)
    public MilestoneView newMilestone(@PathVariable UUID id, @Valid @RequestBody NewMilestone input) {
        return projects.addMilestone(id, input.title(), input.description(), input.targetDate());
    }

    @PostMapping("/admin/projects/{id}/milestones/{milestoneId}/status")
    public MilestoneView updateMilestone(@PathVariable UUID id, @PathVariable UUID milestoneId, @Valid @RequestBody MilestoneUpdate input) {
        return projects.updateMilestone(id, milestoneId, input.status(), input.updateNotes());
    }

    @GetMapping("/pro/projects")
    public Page<ProjectView> clientList(Authentication auth, @RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) {
        return projects.own(auth.getName(), page, size);
    }

    @GetMapping("/pro/projects/{id}")
    public ProjectView clientProject(Authentication auth, @PathVariable UUID id) {
        return projects.ownProject(auth.getName(), id);
    }
}
