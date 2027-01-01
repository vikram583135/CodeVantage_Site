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
public class QuizService {
    private final JdbcTemplate jdbc;private final AccountService accounts;
    public QuizService(JdbcTemplate jdbc,AccountService accounts){this.jdbc=jdbc;this.accounts=accounts;}
    private record QuizRow(UUID id,UUID trackId,String trackTitle,String title,int passPercent,boolean published){}
    private record Question(UUID id,String prompt,List<String> options,int correctIndex,int position){}
    public record QuestionView(UUID id,String prompt,List<String> options,int position){}
    public record AdminQuestion(UUID id,String prompt,List<String> options,int correctIndex,int position){}
    public record QuizSummary(UUID id,UUID trackId,String trackTitle,String title,int passPercent,boolean published,int questionCount){}
    public record AdminQuiz(QuizSummary quiz,List<AdminQuestion> questions){}
    public record StudentQuiz(QuizSummary quiz,List<QuestionView> questions){}
    public record Attempt(UUID id,int correctCount,int totalCount,int scorePercent,boolean passed,Instant submittedAt){}
    public record StudentSummary(QuizSummary quiz,List<Attempt> recentAttempts){}
    private QuizRow row(java.sql.ResultSet r,int n)throws java.sql.SQLException{
        return new QuizRow(r.getObject("id",UUID.class),r.getObject("track_id",UUID.class),r.getString("track_title"),r.getString("title"),r.getInt("pass_percent"),r.getBoolean("published"));
    }
    private static final String SELECT="select q.*,t.title as track_title from learning_quizzes q join learning_tracks t on t.id=q.track_id ";
    private QuizRow find(UUID id,boolean lock){
        var rows=jdbc.query(SELECT+"where q.id=?"+(lock?" for update of q":""),this::row,id);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();
    }
    private List<Question> questions(UUID id){
        return jdbc.query("select * from quiz_questions where quiz_id=? order by position",
            (r,n)->new Question(r.getObject("id",UUID.class),r.getString("prompt"),List.of(r.getString("option_a"),r.getString("option_b"),r.getString("option_c"),r.getString("option_d")),r.getInt("correct_index"),r.getInt("position")),id);
    }
    private QuizSummary summary(QuizRow q){int count=jdbc.queryForObject("select count(*) from quiz_questions where quiz_id=?",Integer.class,q.id());return new QuizSummary(q.id(),q.trackId(),q.trackTitle(),q.title(),q.passPercent(),q.published(),count);}
    private AdminQuiz admin(QuizRow q){return new AdminQuiz(summary(q),questions(q.id()).stream().map(x->new AdminQuestion(x.id(),x.prompt(),x.options(),x.correctIndex(),x.position())).toList());}
    private PageRequest page(int p,int s){return PageRequest.of(Math.max(0,p),Math.max(1,Math.min(s,50)));}
    public Page<AdminQuiz> adminList(int p,int s){
        var page=page(p,s);var rows=jdbc.query(SELECT+"order by q.created_at desc,q.id desc limit ? offset ?",this::row,page.getPageSize(),page.getOffset());
        return new PageImpl<>(rows.stream().map(this::admin).toList(),page,jdbc.queryForObject("select count(*) from learning_quizzes",Long.class));
    }
    @Transactional
    public AdminQuiz create(UUID track,String title,int pass){
        long n=jdbc.queryForObject("select count(*) from learning_tracks where id=? and published=true",Long.class,track);
        if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Publish the learning track first");
        UUID id=UUID.randomUUID();jdbc.update("insert into learning_quizzes(id,track_id,title,pass_percent) values (?,?,?,?)",id,track,title.strip(),pass);
        return admin(find(id,false));
    }
    private QuizRow draft(UUID id){var q=find(id,true);if(q.published())throw new ResponseStatusException(HttpStatus.CONFLICT,"Published quizzes are immutable");return q;}
    @Transactional
    public AdminQuiz addQuestion(UUID id,String prompt,List<String> options,int correct){
        var q=draft(id);var clean=options.stream().map(String::strip).toList();
        if(clean.stream().map(x->x.toLowerCase(Locale.ROOT)).distinct().count()!=4)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Four distinct options are required");
        int pos=jdbc.queryForObject("select coalesce(max(position),0)+1 from quiz_questions where quiz_id=?",Integer.class,id);
        if(pos>50)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Maximum 50 questions");
        jdbc.update("insert into quiz_questions(id,quiz_id,prompt,option_a,option_b,option_c,option_d,correct_index,position) values (?,?,?,?,?,?,?,?,?)",UUID.randomUUID(),id,prompt.strip(),clean.get(0),clean.get(1),clean.get(2),clean.get(3),correct,pos);
        return admin(q);
    }
    @Transactional
    public AdminQuiz publish(UUID id){
        var q=draft(id);
        jdbc.queryForObject("select id from learning_tracks where id=? for update",UUID.class,q.trackId());
        if(questions(id).isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Add a question first");
        jdbc.update("update learning_quizzes set published=true where id=?",id);return admin(find(id,false));
    }
    private QuizRow authorized(UUID student,UUID id){
        var q=find(id,false);
        long n=jdbc.queryForObject("select count(*) from student_enrollments where student_id=? and track_id=?",Long.class,student,q.trackId());
        if(!q.published()||n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);return q;
    }
    private Attempt attempt(java.sql.ResultSet r,int n)throws java.sql.SQLException{return new Attempt(r.getObject("id",UUID.class),r.getInt("correct_count"),r.getInt("total_count"),r.getInt("score_percent"),r.getBoolean("passed"),r.getObject("submitted_at",OffsetDateTime.class).toInstant());}
    private List<Attempt> attempts(UUID student,UUID id,int limit){
        return jdbc.query("select * from quiz_attempts where student_id=? and quiz_id=? order by submitted_at desc,id desc limit ?",this::attempt,student,id,limit);
    }
    public Page<StudentSummary> studentList(String email,int p,int s){
        UUID student=accounts.profile(email).id();var page=page(p,s);
        String where="where q.published=true and exists(select 1 from student_enrollments e where e.student_id=? and e.track_id=q.track_id) ";
        var rows=jdbc.query(SELECT+where+"order by q.created_at desc,q.id desc limit ? offset ?",this::row,student,page.getPageSize(),page.getOffset());
        long total=jdbc.queryForObject("select count(*) from learning_quizzes q "+where,Long.class,student);
        return new PageImpl<>(rows.stream().map(q->new StudentSummary(summary(q),attempts(student,q.id(),10))).toList(),page,total);
    }
    public StudentQuiz studentQuiz(String email,UUID id){
        var q=authorized(accounts.profile(email).id(),id);
        return new StudentQuiz(summary(q),questions(id).stream().map(x->new QuestionView(x.id(),x.prompt(),x.options(),x.position())).toList());
    }
    @Transactional
    public Attempt submit(String email,UUID quizId,UUID submission,Map<UUID,Integer> answers){
        UUID student=accounts.profile(email).id();var quiz=authorized(student,quizId);var questions=questions(quizId);
        jdbc.queryForObject("select id from accounts where id=? for update",UUID.class,student);
        var previous=jdbc.query("select * from quiz_attempts where student_id=? and quiz_id=? and submission_id=?",this::attempt,student,quizId,submission);
        if(!previous.isEmpty())return previous.getFirst();
        if(jdbc.queryForObject("select count(*) from quiz_attempts where student_id=? and submitted_at>now()-interval '1 minute'",Integer.class,student)>=10)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Assessment rate limit");
        if(answers.size()!=questions.size()||questions.stream().anyMatch(q->!answers.containsKey(q.id())||answers.get(q.id())==null||answers.get(q.id())<0||answers.get(q.id())>3))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Answer every question once");
        int correct=(int)questions.stream().filter(q->answers.get(q.id())==q.correctIndex()).count();
        int score=100*correct/questions.size();boolean passed=score>=quiz.passPercent();UUID id=UUID.randomUUID();
        int inserted=jdbc.update("insert into quiz_attempts(id,student_id,quiz_id,submission_id,correct_count,total_count,score_percent,passed) values (?,?,?,?,?,?,?,?) on conflict(student_id,quiz_id,submission_id) do nothing",id,student,quizId,submission,correct,questions.size(),score,passed);
        if(inserted==1)for(var q:questions)jdbc.update("insert into quiz_attempt_answers(attempt_id,question_id,selected_index) values (?,?,?)",id,q.id(),answers.get(q.id()));
        return jdbc.query("select * from quiz_attempts where student_id=? and quiz_id=? and submission_id=?",this::attempt,student,quizId,submission).getFirst();
    }
}
