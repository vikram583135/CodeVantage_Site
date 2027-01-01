package com.codewintage.backend.learning;
import com.codewintage.backend.account.AccountService;
import java.time.*;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OpportunityService {
    public enum Status { SUBMITTED, UNDER_REVIEW, ACCEPTED, DECLINED }
    private final JdbcTemplate jdbc;private final AccountService accounts;
    public OpportunityService(JdbcTemplate jdbc,AccountService accounts){this.jdbc=jdbc;this.accounts=accounts;}
    public record Opportunity(UUID id,String title,String organization,String description,LocalDate deadline,boolean published,boolean open){}
    public record Application(UUID id,UUID opportunityId,String title,String organization,String statement,Status status,String feedback,Instant createdAt){}
    public record AdminApplication(Application application,UUID studentId,String studentName,String studentEmail){}
    private Opportunity row(java.sql.ResultSet r,int n)throws java.sql.SQLException{return new Opportunity(r.getObject("id",UUID.class),r.getString("title"),r.getString("organization"),r.getString("description"),r.getObject("deadline",LocalDate.class),r.getBoolean("published"),r.getBoolean("open"));}
    private Opportunity find(UUID id,boolean lock){var rows=jdbc.query("select * from learning_opportunities where id=?"+(lock?" for update":""),this::row,id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();}
    private PageRequest page(int p,int s){return PageRequest.of(Math.max(0,p),Math.max(1,Math.min(s,100)));}
    public Page<Opportunity> opportunities(boolean student,int p,int s){
        var page=page(p,s);String where=student?" where published=true and open=true and (deadline is null or deadline>=(current_timestamp at time zone 'Asia/Kolkata')::date)":"";
        var rows=jdbc.query("select * from learning_opportunities"+where+" order by created_at desc,id desc limit ? offset ?",this::row,page.getPageSize(),page.getOffset());
        return new PageImpl<>(rows,page,jdbc.queryForObject("select count(*) from learning_opportunities"+where,Long.class));
    }
    public Opportunity create(String title,String org,String description,LocalDate deadline){
        UUID id=UUID.randomUUID();jdbc.update("insert into learning_opportunities(id,title,organization,description,deadline) values (?,?,?,?,?)",id,title.strip(),org.strip(),description.strip(),deadline);return find(id,false);
    }
    @Transactional
    public Opportunity setOpen(UUID id,boolean open){
        var o=find(id,true);
        if(open&&o.deadline()!=null&&o.deadline().isBefore(LocalDate.now(ZoneId.of("Asia/Kolkata"))))throw new ResponseStatusException(HttpStatus.CONFLICT,"Deadline has passed");
        jdbc.update("update learning_opportunities set published=true,open=? where id=?",open,id);return find(id,false);
    }
    private static final String APP="select a.*,o.title,o.organization from opportunity_applications a join learning_opportunities o on o.id=a.opportunity_id ";
    private Application application(java.sql.ResultSet r,int n)throws java.sql.SQLException{return new Application(r.getObject("id",UUID.class),r.getObject("opportunity_id",UUID.class),r.getString("title"),r.getString("organization"),r.getString("statement"),Status.valueOf(r.getString("status")),r.getString("feedback"),r.getObject("created_at",OffsetDateTime.class).toInstant());}
    @Transactional
    public Application apply(String email,UUID opportunityId,String statement){
        var o=find(opportunityId,true);
        if(!o.published()||!o.open()||(o.deadline()!=null&&o.deadline().isBefore(LocalDate.now(ZoneId.of("Asia/Kolkata")))))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        UUID student=accounts.profile(email).id(),id=UUID.randomUUID();
        jdbc.update("insert into opportunity_applications(id,opportunity_id,student_id,statement,status) values (?,?,?,?,'SUBMITTED') on conflict(opportunity_id,student_id) do nothing",id,opportunityId,student,statement.strip());
        return jdbc.query(APP+"where a.opportunity_id=? and a.student_id=?",this::application,opportunityId,student).getFirst();
    }
    public Page<Application> own(String email,int p,int s){
        UUID student=accounts.profile(email).id();var page=page(p,s);var rows=jdbc.query(APP+"where a.student_id=? order by a.created_at desc,a.id desc limit ? offset ?",this::application,student,page.getPageSize(),page.getOffset());
        return new PageImpl<>(rows,page,jdbc.queryForObject("select count(*) from opportunity_applications where student_id=?",Long.class,student));
    }
    public Page<AdminApplication> all(int p,int s){
        var page=page(p,s);
        var rows=jdbc.query("select a.*,o.title,o.organization,u.name,u.email from opportunity_applications a join learning_opportunities o on o.id=a.opportunity_id join accounts u on u.id=a.student_id order by a.created_at desc,a.id desc limit ? offset ?",
            (r,n)->new AdminApplication(application(r,n),r.getObject("student_id",UUID.class),r.getString("name"),r.getString("email")),page.getPageSize(),page.getOffset());
        return new PageImpl<>(rows,page,jdbc.queryForObject("select count(*) from opportunity_applications",Long.class));
    }
    @Transactional
    public Application review(UUID id,Status next,String feedback){
        var rows=jdbc.query(APP+"where a.id=? for update of a",this::application,id);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var current=rows.getFirst().status();
        if(!(current==Status.SUBMITTED&&next==Status.UNDER_REVIEW)&&!(current==Status.UNDER_REVIEW&&(next==Status.ACCEPTED||next==Status.DECLINED)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Invalid application transition");
        if(next==Status.DECLINED&&(feedback==null||feedback.isBlank()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Add feedback for a declined application");
        jdbc.update("update opportunity_applications set status=?,feedback=?,updated_at=current_timestamp where id=?",next.name(),feedback==null?null:feedback.strip(),id);
        return jdbc.query(APP+"where a.id=?",this::application,id).getFirst();
    }
}
