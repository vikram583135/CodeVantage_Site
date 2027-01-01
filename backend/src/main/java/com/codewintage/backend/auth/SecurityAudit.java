package com.codewintage.backend.auth;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SecurityAudit {
    private final JdbcTemplate jdbc;
    public SecurityAudit(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public void record(UUID account,String action,String route,int status){
        jdbc.update("insert into audit_events(id,account_id,action,route,status) values (?,?,?,?,?)",UUID.randomUUID(),account,action,route,status);
    }
}
