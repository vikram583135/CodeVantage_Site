package com.codewintage.backend.learning;

import com.codewintage.backend.account.AccountService;
import java.util.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LearningService {
    public enum Level { BEGINNER, INTERMEDIATE, ADVANCED }
    public enum Format { TEXT, ARTICLE, VIDEO }
    private final JdbcTemplate jdbc;private final AccountService accounts;
    public LearningService(JdbcTemplate jdbc,AccountService accounts){this.jdbc=jdbc;this.accounts=accounts;}
    public record LessonOutline(UUID id,String title,int position){}
    public record ModuleOutline(UUID id,String title,String description,int position,List<LessonOutline> lessons){}
    public record Track(UUID id,String title,String description,String category,Level level,boolean published,boolean archived,Instant createdAt,List<ModuleOutline> modules){}
    public record Lesson(UUID id,String title,String body,int position,Format format,String videoUrl,Integer durationSeconds){}
    private record Row(UUID id,String title,String description,String category,Level level,boolean published,boolean archived,Instant createdAt){}
    private Row row(java.sql.ResultSet r,int n)throws java.sql.SQLException{
        return new Row(r.getObject("id",UUID.class),r.getString("title"),r.getString("description"),r.getString("category"),Level.valueOf(r.getString("level")),r.getBoolean("published"),r.getBoolean("archived"),r.getObject("created_at",OffsetDateTime.class).toInstant());
    }
    private Track view(Row r){
        var modules=jdbc.query("select id,title,description,position from learning_modules where track_id=? order by position",
            (m,n)->new ModuleOutline(m.getObject("id",UUID.class),m.getString("title"),m.getString("description"),m.getInt("position"),
                jdbc.query("select id,title,position from learning_lessons where module_id=? order by position",
                    (l,k)->new LessonOutline(l.getObject("id",UUID.class),l.getString("title"),l.getInt("position")),m.getObject("id",UUID.class))),r.id());
        return new Track(r.id(),r.title(),r.description(),r.category(),r.level(),r.published(),r.archived(),r.createdAt(),modules);
    }
    private Row find(UUID id,boolean publishedOnly,boolean lock){
        var rows=jdbc.query("select * from learning_tracks where id=?"+(publishedOnly?" and published=true and archived=false":"")+(lock?" for update":""),this::row,id);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();
    }
    private Row draft(UUID id){
        var r=find(id,false,true);if(r.published())throw new ResponseStatusException(HttpStatus.CONFLICT,"Published tracks are immutable for this version");return r;
    }
    public Page<Track> list(boolean publicOnly,int p,int s){
        var page=PageRequest.of(Math.max(0,p),Math.max(1,Math.min(50,s)));
        String where=publicOnly?" where published=true and archived=false":"";
        var rows=jdbc.query("select * from learning_tracks"+where+" order by created_at desc,id desc limit ? offset ?",this::row,page.getPageSize(),page.getOffset());
        long total=jdbc.queryForObject("select count(*) from learning_tracks"+where,Long.class);
        return new PageImpl<>(rows.stream().map(this::view).toList(),page,total);
    }
    public Track publicTrack(UUID id){return view(find(id,true,false));}
    @Transactional
    public Track create(String title,String description,String category,Level level){
        UUID id=UUID.randomUUID();jdbc.update("insert into learning_tracks(id,title,description,category,level) values (?,?,?,?,?)",id,title.strip(),description.strip(),category.strip(),level.name());
        return view(find(id,false,false));
    }
    @Transactional
    public Track updateDraft(UUID id,String title,String description,String category,Level level){
        draft(id);
        jdbc.update("update learning_tracks set title=?,description=?,category=?,level=? where id=?",title.strip(),description.strip(),category.strip(),level.name(),id);
        return view(find(id,false,false));
    }
    @Transactional
    public Track archive(UUID id,boolean archived){
        var track=find(id,false,true);
        if(!track.published())throw new ResponseStatusException(HttpStatus.CONFLICT,"Only published tracks can be archived");
        jdbc.update("update learning_tracks set archived=? where id=?",archived,id);
        return view(find(id,false,false));
    }
    @Transactional
    public Track addModule(UUID trackId,String title,String description){
        draft(trackId);int position=jdbc.queryForObject("select coalesce(max(position),0)+1 from learning_modules where track_id=?",Integer.class,trackId);
        jdbc.update("insert into learning_modules(id,track_id,title,description,position) values (?,?,?,?,?)",UUID.randomUUID(),trackId,title.strip(),description==null?null:description.strip(),position);
        return view(find(trackId,false,false));
    }
    @Transactional
    public Track addLesson(UUID trackId,UUID moduleId,String title,String body){
        return addLesson(trackId,moduleId,title,body,Format.TEXT,null,null);
    }
    @Transactional
    public Track addLesson(UUID trackId,UUID moduleId,String title,String body,Format format,String videoUrl,Integer duration){
        format=format==null?Format.TEXT:format;
        if(format==Format.VIDEO){
            try{var uri=java.net.URI.create(videoUrl);
                if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getPort()!=-1||!Set.of("www.youtube.com","youtube.com","youtu.be","vimeo.com","www.vimeo.com").contains(uri.getHost().toLowerCase(Locale.ROOT))||duration==null||duration<1||duration>14400)throw new IllegalArgumentException();
            }catch(RuntimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"An approved HTTPS video link and duration are required");}
        }else if(videoUrl!=null||duration!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Media applies only to video lessons");
        draft(trackId);
        long matching=jdbc.queryForObject("select count(*) from learning_modules where id=? and track_id=?",Long.class,moduleId,trackId);
        if(matching==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        int position=jdbc.queryForObject("select coalesce(max(position),0)+1 from learning_lessons where module_id=?",Integer.class,moduleId);
        jdbc.update("insert into learning_lessons(id,module_id,title,body,position,format,video_url,duration_seconds) values (?,?,?,?,?,?,?,?)",UUID.randomUUID(),moduleId,title.strip(),body.strip(),position,format.name(),videoUrl,duration);
        return view(find(trackId,false,false));
    }
    @Transactional
    public Track publish(UUID id){
        var track=draft(id);var modules=view(track).modules();
        if(modules.isEmpty()||modules.stream().anyMatch(m->m.lessons().isEmpty()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Each module needs at least one lesson");
        jdbc.update("update learning_tracks set published=true where id=?",id);return view(find(id,false,false));
    }
    @Transactional
    public Track enroll(String email,UUID id){
        var track=find(id,true,false);UUID student=accounts.profile(email).id();
        jdbc.update("insert into student_enrollments(student_id,track_id) values (?,?) on conflict do nothing",student,id);return view(track);
    }
    public Page<Track> enrolled(String email,int p,int s){
        UUID student=accounts.profile(email).id();var page=PageRequest.of(Math.max(0,p),Math.max(1,Math.min(s,50)));
        var rows=jdbc.query("select t.* from learning_tracks t join student_enrollments e on t.id=e.track_id where e.student_id=? and t.published=true order by e.enrolled_at desc,t.id desc limit ? offset ?",this::row,student,page.getPageSize(),page.getOffset());
        long total=jdbc.queryForObject("select count(*) from student_enrollments e join learning_tracks t on t.id=e.track_id where e.student_id=? and t.published=true",Long.class,student);
        return new PageImpl<>(rows.stream().map(this::view).toList(),page,total);
    }
    private Lesson lesson(java.sql.ResultSet r,int n)throws java.sql.SQLException{return new Lesson(r.getObject("id",UUID.class),r.getString("title"),r.getString("body"),r.getInt("position"),Format.valueOf(r.getString("format")),r.getString("video_url"),r.getObject("duration_seconds",Integer.class));}
    public Lesson lessonForStudent(String email,UUID lessonId){
        var rows=jdbc.query("select l.* from learning_lessons l join learning_modules m on m.id=l.module_id join learning_tracks t on t.id=m.track_id join student_enrollments e on e.track_id=t.id where l.id=? and e.student_id=? and t.published=true",this::lesson,lessonId,accounts.profile(email).id());
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();
    }
    public Lesson lessonForAdmin(UUID id){var rows=jdbc.query("select * from learning_lessons where id=?",this::lesson,id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();}
}
