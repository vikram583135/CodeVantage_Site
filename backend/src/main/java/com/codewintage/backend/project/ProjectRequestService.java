package com.codewintage.backend.project;

import com.codewintage.backend.communication.NotificationService;

import com.codewintage.backend.account.AccountService;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProjectRequestService {
    private final ProjectRequestRepository requests;
    private final AccountService accounts;
    private final NotificationService notifications;
    public ProjectRequestService(ProjectRequestRepository requests, AccountService accounts, NotificationService notifications) {
        this.requests = requests;
        this.accounts = accounts;
        this.notifications = notifications;
    }

    private UUID owner(String email) { return accounts.profile(email).id(); }
    private PageRequest page(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)),
            Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }

    @Transactional
    public ProjectRequestView submit(String email, String title, String description, Long budget, LocalDate target) {
        var request = requests.saveAndFlush(new ProjectRequest(owner(email), title, description, budget, target));
        notifications.toAdmins(null,"REQUEST_SUBMITTED","A client submitted a software request",request.getOwnerId());
        return ProjectRequestView.from(request);
    }

    public Page<ProjectRequestView> listOwn(String email, int page, int size) {
        return requests.findByOwnerId(owner(email), page(page, size)).map(ProjectRequestView::from);
    }

    public ProjectRequestView getOwn(String email, UUID id) {
        return requests.findByIdAndOwnerId(id, owner(email)).map(ProjectRequestView::from)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Page<ProjectRequestView> listAll(int page, int size) {
        return requests.findAll(page(page, size)).map(ProjectRequestView::from);
    }

    @Transactional
    public ProjectRequestView review(UUID id, RequestStatus next, String notes) {
        var request = requests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!request.getStatus().permits(next)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid status transition");
        }
        if (next == RequestStatus.DECLINED && (notes == null || notes.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a reason for declining");
        }
        request.review(next, notes);
        try {
            var saved = requests.saveAndFlush(request);
            notifications.toUser(saved.getOwnerId(),null,"REQUEST_REVIEWED","Your software request status was updated");
            return ProjectRequestView.from(saved);
        } catch (OptimisticLockingFailureException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Request changed; refresh before reviewing again");
        }
    }
}
