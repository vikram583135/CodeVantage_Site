package com.codewintage.backend.project;

import com.codewintage.backend.communication.NotificationService;

import com.codewintage.backend.account.AccountService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ActiveProjectService {
    private final ActiveProjectRepository projects;
    private final ProjectMilestoneRepository milestones;
    private final ProjectRequestRepository requests;
    private final AccountService accounts;
    private final NotificationService notifications;

    public ActiveProjectService(ActiveProjectRepository projects, ProjectMilestoneRepository milestones,
        ProjectRequestRepository requests, AccountService accounts, NotificationService notifications) {
        this.projects = projects;
        this.milestones = milestones;
        this.requests = requests;
        this.accounts = accounts;
        this.notifications = notifications;
    }

    public record MilestoneView(UUID id, String title, String description, LocalDate targetDate,
        MilestoneStatus status, String updateNotes, Instant updatedAt) {
        static MilestoneView from(ProjectMilestone m) {
            return new MilestoneView(m.getId(), m.getTitle(), m.getDescription(), m.getTargetDate(),
                m.getStatus(), m.getUpdateNotes(), m.getUpdatedAt());
        }
    }

    public record ProjectView(UUID id, UUID requestId, UUID ownerId, String title, Instant createdAt,
        int progress, int completedMilestones, int totalMilestones, List<MilestoneView> milestones) {}

    private ProjectView view(ActiveProject project, List<ProjectMilestone> items) {
        int completed = (int) items.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count();
        int progress = items.isEmpty() ? 0 : 100 * completed / items.size();
        return new ProjectView(project.getId(), project.getRequestId(), project.getOwnerId(), project.getTitle(),
            project.getCreatedAt(), progress, completed, items.size(), items.stream().map(MilestoneView::from).toList());
    }

    private PageRequest page(int number, int size) {
        return PageRequest.of(Math.max(0, number), Math.max(1, Math.min(100, size)),
            Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }

    private Page<ProjectView> views(Page<ActiveProject> result) {
        if (result.isEmpty()) return result.map(project -> view(project, List.of()));
        var grouped = milestones.findByProjectIdInOrderByCreatedAtAsc(result.getContent().stream().map(ActiveProject::getId).toList())
            .stream().collect(Collectors.groupingBy(ProjectMilestone::getProjectId));
        return result.map(project -> view(project, grouped.getOrDefault(project.getId(), List.of())));
    }

    @Transactional
    public ProjectView start(UUID requestId) {
        var request = requests.findById(requestId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (request.getStatus() != RequestStatus.ACCEPTED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only accepted requests become projects");
        if (projects.findByRequestId(requestId).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Project already started");
        try {
            var project = projects.saveAndFlush(new ActiveProject(request));
            notifications.toUser(project.getOwnerId(),project.getId(),"PROJECT_STARTED","Your accepted request is now an active project");
            return view(project,List.of());
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Project already started");
        }
    }

    public Page<ProjectView> own(String email, int number, int size) {
        return views(projects.findByOwnerId(accounts.profile(email).id(), page(number, size)));
    }

    public ProjectView ownProject(String email, UUID id) {
        var project = projects.findByIdAndOwnerId(id, accounts.profile(email).id())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return view(project, milestones.findByProjectIdOrderByCreatedAtAsc(id));
    }

    public Page<ProjectView> all(int number, int size) {
        return views(projects.findAll(page(number, size)));
    }

    @Transactional
    public MilestoneView addMilestone(UUID id, String title, String description, LocalDate targetDate) {
        var project=projects.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var added=milestones.saveAndFlush(new ProjectMilestone(id,title,description,targetDate));
        notifications.toUser(project.getOwnerId(),id,"MILESTONE_ADDED","A new project milestone was added");
        return MilestoneView.from(added);
    }

    @Transactional
    public MilestoneView updateMilestone(UUID projectId, UUID milestoneId, MilestoneStatus next, String notes) {
        var m = milestones.findByIdAndProjectId(milestoneId, projectId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!m.getStatus().permits(next)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid milestone transition");
        m.advance(next, notes);
        try {
            var saved=milestones.saveAndFlush(m);
            var project=projects.findById(projectId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
            notifications.toUser(project.getOwnerId(),projectId,"MILESTONE_UPDATED","A project milestone was updated");
            return MilestoneView.from(saved);
        } catch (OptimisticLockingFailureException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Milestone changed; refresh before updating");
        }
    }
}
