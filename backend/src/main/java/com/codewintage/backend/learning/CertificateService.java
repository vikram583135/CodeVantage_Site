package com.codewintage.backend.learning;

import com.codewintage.backend.account.AccountService;
import java.time.*;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CertificateService {
    private final JdbcTemplate jdbc;private final AccountService accounts;private final LearningService learning;
    public CertificateService(JdbcTemplate jdbc,AccountService accounts,LearningService learning){this.jdbc=jdbc;this.accounts=accounts;this.learning=learning;}
    public record Certificate(UUID id,UUID trackId,String code,String studentName,String trackTitle,int completedLessons,int passedAssessments,Instant issuedAt,boolean revoked){}
    public record Eligibility(UUID trackId,String trackTitle,int completedLessons,int totalLessons,int passedAssessments,int totalAssessments,boolean eligible,Certificate certificate){}
    public record AdminCertificate(Certificate certificate,UUID studentId,String email,String revocationReason,Instant revokedAt){}
    private Certificate certificate(java.sql.ResultSet r,int n)throws java.sql.SQLException{
        var revoked=r.getObject("revoked_at",OffsetDateTime.class);
        return new Certificate(r.getObject("id",UUID.class),r.getObject("track_id",UUID.class),r.getString("code"),r.getString("student_name"),r.getString("track_title"),r.getInt("completed_lessons"),r.getInt("passed_assessments"),r.getObject("issued_at",OffsetDateTime.class).toInstant(),revoked!=null);
    }
    private Optional<Certificate> find(UUID student,UUID track){
        return jdbc.query("select * from learning_certificates where student_id=? and track_id=?",this::certificate,student,track).stream().findFirst();
    }
    private Eligibility eligibility(UUID student,UUID track,String title){
        int total=jdbc.queryForObject("select count(*) from learning_lessons l join learning_modules m on l.module_id=m.id where m.track_id=?",Integer.class,track);
        int completed=jdbc.queryForObject("select count(*) from lesson_completions c join learning_lessons l on c.lesson_id=l.id join learning_modules m on l.module_id=m.id where c.student_id=? and m.track_id=?",Integer.class,student,track);
        int quizzes=jdbc.queryForObject("select count(*) from learning_quizzes where track_id=? and published=true",Integer.class,track);
        int passed=jdbc.queryForObject("select count(*) from learning_quizzes q where q.track_id=? and q.published=true and exists(select 1 from quiz_attempts a where a.quiz_id=q.id and a.student_id=? and a.passed=true)",Integer.class,track,student);
        return new Eligibility(track,title,completed,total,passed,quizzes,total>0&&total==completed&&quizzes>0&&quizzes==passed,find(student,track).orElse(null));
    }
    public Page<Eligibility> eligible(String email,int p,int s){
        UUID student=accounts.profile(email).id();return learning.enrolled(email,p,s).map(t->eligibility(student,t.id(),t.title()));
    }
    @Transactional
    public Certificate issue(String email,UUID trackId){
        var student=accounts.profile(email);
        // Lock the track to coordinate with assessment publication and preserve issuance criteria.
        var track=jdbc.query("select t.title from learning_tracks t join student_enrollments e on t.id=e.track_id where t.id=? and e.student_id=? and t.published=true for update of t",
            (r,n)->r.getString(1),trackId,student.id());
        if(track.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var e=eligibility(student.id(),trackId,track.getFirst());
        if(e.certificate()!=null)return e.certificate();
        if(!e.eligible())throw new ResponseStatusException(HttpStatus.CONFLICT,"Complete all lessons and pass all published assessments first");
        UUID id=UUID.randomUUID();String code="CWT-"+UUID.randomUUID().toString().replace("-","").toUpperCase(Locale.ROOT);
        jdbc.update("insert into learning_certificates(id,student_id,track_id,code,student_name,track_title,completed_lessons,passed_assessments) values (?,?,?,?,?,?,?,?) on conflict(student_id,track_id) do nothing",
            id,student.id(),trackId,code,student.name(),track.getFirst(),e.completedLessons(),e.passedAssessments());
        return find(student.id(),trackId).orElseThrow();
    }
    public Certificate verify(String code){
        var rows=jdbc.query("select * from learning_certificates where code=?",this::certificate,code.toUpperCase(Locale.ROOT));
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();
    }
    private PageRequest page(int p,int s){return PageRequest.of(Math.max(0,p),Math.max(1,Math.min(s,100)));}
    public Page<AdminCertificate> admin(int p,int s){
        var page=page(p,s);
        var rows=jdbc.query("select c.*,a.email from learning_certificates c join accounts a on c.student_id=a.id order by c.issued_at desc,c.id desc limit ? offset ?",
            (r,n)->{var revoked=r.getObject("revoked_at",OffsetDateTime.class);return new AdminCertificate(certificate(r,n),r.getObject("student_id",UUID.class),r.getString("email"),r.getString("revocation_reason"),revoked==null?null:revoked.toInstant());},page.getPageSize(),page.getOffset());
        return new PageImpl<>(rows,page,jdbc.queryForObject("select count(*) from learning_certificates",Long.class));
    }
    @Transactional
    public void revoke(String admin,UUID id,String reason){
        if(jdbc.update("update learning_certificates set revoked_at=current_timestamp,revocation_reason=?,revoked_by=? where id=? and revoked_at is null",reason.strip(),accounts.profile(admin).id(),id)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
