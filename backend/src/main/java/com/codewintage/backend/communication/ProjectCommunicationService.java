package com.codewintage.backend.communication;

import com.codewintage.backend.account.*;
import com.codewintage.backend.project.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProjectCommunicationService {
    private final JdbcTemplate jdbc;private final ActiveProjectRepository projects;private final AccountService accounts;private final NotificationService notifications;
    public ProjectCommunicationService(JdbcTemplate jdbc,ActiveProjectRepository projects,AccountService accounts,NotificationService notifications){
        this.jdbc=jdbc;this.projects=projects;this.accounts=accounts;this.notifications=notifications;
    }
    public record Message(UUID id,UUID senderId,String senderName,String senderRole,String body,Instant createdAt){}
    private ActiveProject authorized(UUID id,AccountView account){
        if(account.role().equals("admin"))return projects.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(account.role().equals("pro"))return projects.findByIdAndOwnerId(id,account.id()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    public Page<Message> messages(String email,UUID projectId,int p,int s){
        authorized(projectId,accounts.profile(email));
        var page=PageRequest.of(Math.max(0,p),Math.max(1,Math.min(s,100)));
        var rows=jdbc.query("select m.id,m.sender_id,a.name,a.role,m.body,m.created_at from project_messages m join accounts a on a.id=m.sender_id where m.project_id=? order by m.created_at desc,m.id desc limit ? offset ?",
            (r,n)->new Message(r.getObject("id",UUID.class),r.getObject("sender_id",UUID.class),r.getString("name"),r.getString("role").toLowerCase(java.util.Locale.ROOT),r.getString("body"),r.getObject("created_at",OffsetDateTime.class).toInstant()),
            projectId,page.getPageSize(),page.getOffset());
        long total=jdbc.queryForObject("select count(*) from project_messages where project_id=?",Long.class,projectId);
        return new PageImpl<>(rows,page,total);
    }
    @Transactional
    public Message send(String email,UUID projectId,String body){
        var sender=accounts.profile(email);var project=authorized(projectId,sender);var id=UUID.randomUUID();
        var time=Instant.now();var text=body.strip();
        jdbc.update("insert into project_messages(id,project_id,sender_id,body,created_at) values (?,?,?,?,?)",id,projectId,sender.id(),text,OffsetDateTime.ofInstant(time,java.time.ZoneOffset.UTC));
        if(sender.role().equals("admin"))notifications.toUser(project.getOwnerId(),projectId,"MESSAGE","New message from the project team");
        else notifications.toAdmins(projectId,"MESSAGE","New message from a client",sender.id());
        return new Message(id,sender.id(),sender.name(),sender.role(),text,time);
    }
}
