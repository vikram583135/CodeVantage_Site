package com.codewintage.backend.communication;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotificationService {
    private final JdbcTemplate jdbc;
    public NotificationService(JdbcTemplate jdbc){ this.jdbc=jdbc; }
    public record Notification(UUID id,UUID projectId,String kind,String summary,Instant createdAt,Instant readAt){}
    public record Inbox(Page<Notification> items,long unreadCount){}
    public void toUser(UUID recipient,UUID projectId,String kind,String summary){
        jdbc.update("insert into account_notifications(id,recipient_id,project_id,kind,summary) values (?,?,?,?,?)",UUID.randomUUID(),recipient,projectId,kind,summary);
    }
    public void toAdmins(UUID projectId,String kind,String summary,UUID exclude){
        jdbc.update("insert into account_notifications(id,recipient_id,project_id,kind,summary) select gen_random_uuid(),id,?,?,? from accounts where role='ADMIN' and (cast(? as uuid) is null or id<>?)",projectId,kind,summary,exclude,exclude);
    }
    private Instant time(java.sql.ResultSet r,String column)throws java.sql.SQLException{
        var v=r.getObject(column,OffsetDateTime.class);return v==null?null:v.toInstant();
    }
    public Inbox inbox(UUID recipient,int number,int limit){
        var page=PageRequest.of(Math.max(0,number),Math.max(1,Math.min(limit,100)));
        var rows=jdbc.query("select id,project_id,kind,summary,created_at,read_at from account_notifications where recipient_id=? order by created_at desc,id desc limit ? offset ?",
            (r,n)->new Notification(r.getObject("id",UUID.class),r.getObject("project_id",UUID.class),r.getString("kind"),r.getString("summary"),time(r,"created_at"),time(r,"read_at")),
            recipient,page.getPageSize(),page.getOffset());
        long total=jdbc.queryForObject("select count(*) from account_notifications where recipient_id=?",Long.class,recipient);
        long unread=jdbc.queryForObject("select count(*) from account_notifications where recipient_id=? and read_at is null",Long.class,recipient);
        return new Inbox(new PageImpl<>(rows,page,total),unread);
    }
    public void markRead(UUID recipient,UUID id){
        if(jdbc.update("update account_notifications set read_at=coalesce(read_at,current_timestamp) where recipient_id=? and id=?",recipient,id)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
