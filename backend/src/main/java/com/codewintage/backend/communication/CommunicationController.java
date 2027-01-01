package com.codewintage.backend.communication;

import com.codewintage.backend.account.AccountService;
import com.codewintage.backend.communication.ProjectCommunicationService.Message;
import com.codewintage.backend.communication.NotificationService.Inbox;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping({"/api/pro","/api/admin"})
public class CommunicationController {
    private final ProjectCommunicationService messages;private final NotificationService notifications;private final AccountService accounts;
    public CommunicationController(ProjectCommunicationService messages,NotificationService notifications,AccountService accounts){this.messages=messages;this.notifications=notifications;this.accounts=accounts;}
    public record SendMessage(@NotBlank @Size(max=3000) String body){}
    @GetMapping("/projects/{id}/messages")
    public Page<Message> list(Authentication auth,@PathVariable UUID id,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="30")int size){return messages.messages(auth.getName(),id,page,size);}
    @PostMapping("/projects/{id}/messages") @ResponseStatus(HttpStatus.CREATED)
    public Message send(Authentication auth,@PathVariable UUID id,@Valid @RequestBody SendMessage input){return messages.send(auth.getName(),id,input.body());}
    @GetMapping("/notifications")
    public Inbox inbox(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return notifications.inbox(accounts.profile(auth.getName()).id(),page,size);}
    @PostMapping("/notifications/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(Authentication auth,@PathVariable UUID id){notifications.markRead(accounts.profile(auth.getName()).id(),id);}
}
