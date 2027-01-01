package com.codewintage.backend.learning;
import com.codewintage.backend.account.AccountService;
import java.net.URI;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ResourceService {
    public enum Kind { ARTICLE, VIDEO, DOCUMENT, REFERENCE }
    private final JdbcTemplate jdbc;private final AccountService accounts;
    public ResourceService(JdbcTemplate jdbc,AccountService accounts){this.jdbc=jdbc;this.accounts=accounts;}
    public record Resource(UUID id,UUID trackId,String trackTitle,String title,String description,String url,Kind kind,boolean published){}
    private static final String BASE="select r.*,t.title as track_title from learning_resources r left join learning_tracks t on t.id=r.track_id ";
    private Resource row(java.sql.ResultSet r,int n)throws java.sql.SQLException{return new Resource(r.getObject("id",UUID.class),r.getObject("track_id",UUID.class),r.getString("track_title"),r.getString("title"),r.getString("description"),r.getString("url"),Kind.valueOf(r.getString("kind")),r.getBoolean("published"));}
    private Resource find(UUID id){var rows=jdbc.query(BASE+"where r.id=?",this::row,id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();}
    private String validUrl(String url){
        try{var uri=URI.create(url.strip());if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)throw new IllegalArgumentException();return uri.toASCIIString();}
        catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter a valid HTTPS resource URL");}
    }
    public Resource create(UUID track,String title,String description,String url,Kind kind){
        if(track!=null&&jdbc.queryForObject("select count(*) from learning_tracks where id=? and published=true",Long.class,track)==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        UUID id=UUID.randomUUID();String clean=validUrl(url);
        if(clean.length()>2000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"URL is too long");
        jdbc.update("insert into learning_resources(id,track_id,title,description,url,kind) values (?,?,?,?,?,?)",id,track,title.strip(),description==null?null:description.strip(),clean,kind.name());return find(id);
    }
    public Resource visibility(UUID id,boolean published){
        if(jdbc.update("update learning_resources set published=? where id=?",published,id)==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);return find(id);
    }
    public Page<Resource> list(String email,int p,int s){
        var page=PageRequest.of(Math.max(0,p),Math.max(1,Math.min(s,100)));
        if(email==null){
            var rows=jdbc.query(BASE+"order by r.created_at desc,r.id desc limit ? offset ?",this::row,page.getPageSize(),page.getOffset());
            return new PageImpl<>(rows,page,jdbc.queryForObject("select count(*) from learning_resources",Long.class));
        }
        UUID student=accounts.profile(email).id();
        String where="where r.published=true and (r.track_id is null or exists(select 1 from student_enrollments e where e.track_id=r.track_id and e.student_id=?)) ";
        var rows=jdbc.query(BASE+where+"order by r.created_at desc,r.id desc limit ? offset ?",this::row,student,page.getPageSize(),page.getOffset());
        return new PageImpl<>(rows,page,jdbc.queryForObject("select count(*) from learning_resources r "+where,Long.class,student));
    }
}
