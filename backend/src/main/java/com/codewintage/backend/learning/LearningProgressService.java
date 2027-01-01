package com.codewintage.backend.learning;

import com.codewintage.backend.account.AccountService;
import com.codewintage.backend.learning.LearningService.Track;
import java.util.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningProgressService {
    private final JdbcTemplate jdbc;private final LearningService learning;private final AccountService accounts;
    public LearningProgressService(JdbcTemplate jdbc,LearningService learning,AccountService accounts){this.jdbc=jdbc;this.learning=learning;this.accounts=accounts;}
    public record Progress(UUID trackId,int totalLessons,int completedLessons,int percentage,List<UUID> completedLessonIds){}
    public record Enrollment(Track track,Progress progress){}
    public record AdminProgress(UUID studentId,String name,String email,UUID trackId,String trackTitle,int totalLessons,int completedLessons,int percentage,Instant enrolledAt){}
    private Progress progress(UUID student,UUID track){
        int total=jdbc.queryForObject("select count(*) from learning_lessons l join learning_modules m on m.id=l.module_id where m.track_id=?",Integer.class,track);
        var completed=jdbc.query("select c.lesson_id from lesson_completions c join learning_lessons l on l.id=c.lesson_id join learning_modules m on m.id=l.module_id where c.student_id=? and m.track_id=? order by m.position,l.position",
            (r,n)->r.getObject("lesson_id",UUID.class),student,track);
        return new Progress(track,total,completed.size(),total==0?0:100*completed.size()/total,completed);
    }
    public Page<Enrollment> enrolled(String email,int p,int s){
        UUID student=accounts.profile(email).id();
        return learning.enrolled(email,p,s).map(track->new Enrollment(track,progress(student,track.id())));
    }
    @Transactional
    public Progress complete(String email,UUID id){
        learning.lessonForStudent(email,id);
        UUID student=accounts.profile(email).id();
        UUID track=jdbc.queryForObject("select m.track_id from learning_lessons l join learning_modules m on m.id=l.module_id where l.id=?",UUID.class,id);
        jdbc.update("insert into lesson_completions(student_id,lesson_id) values (?,?) on conflict do nothing",student,id);
        return progress(student,track);
    }
    public Page<AdminProgress> admin(int p,int s){
        var page=PageRequest.of(Math.max(0,p),Math.max(1,Math.min(s,100)));
        var rows=jdbc.query("select e.student_id,e.track_id,e.enrolled_at,a.name,a.email,t.title from student_enrollments e join accounts a on a.id=e.student_id join learning_tracks t on t.id=e.track_id where t.published=true order by e.enrolled_at desc,e.student_id,e.track_id limit ? offset ?",
            (r,n)->{
                UUID student=r.getObject("student_id",UUID.class),track=r.getObject("track_id",UUID.class);var progress=progress(student,track);
                return new AdminProgress(student,r.getString("name"),r.getString("email"),track,r.getString("title"),progress.totalLessons(),progress.completedLessons(),progress.percentage(),r.getObject("enrolled_at",OffsetDateTime.class).toInstant());
            },page.getPageSize(),page.getOffset());
        long total=jdbc.queryForObject("select count(*) from student_enrollments e join learning_tracks t on t.id=e.track_id where t.published=true",Long.class);
        return new PageImpl<>(rows,page,total);
    }
}
