package com.codewintage.backend.coding;

import com.codewintage.backend.account.AccountService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CodingCatalogService {
    public enum Difficulty { EASY, MEDIUM, HARD }
    public enum Language { JAVA, PYTHON, CPP }
    public enum Status { DRAFT, PUBLISHED, ARCHIVED }

    private final JdbcTemplate jdbc;
    private final AccountService accounts;
    public CodingCatalogService(JdbcTemplate jdbc, AccountService accounts) {
        this.jdbc = jdbc;
        this.accounts = accounts;
    }

    public record LanguageStarter(Language language, String starterCode) {}
    public record TestCase(UUID id, int position, boolean sample, String inputText, String expectedOutput) {}
    public record ProblemSummary(UUID id, UUID problemId, int version, String title, String topic,
                                 Difficulty difficulty, Status status, boolean solved, Instant createdAt) {}
    public record ProblemContent(UUID id, UUID problemId, int version, String title, String statement,
                                 String topic, Difficulty difficulty, String inputFormat, String outputFormat,
                                 String constraintsText, int timeLimitMs, int memoryLimitMb, Status status,
                                 boolean solved, List<LanguageStarter> languages, List<TestCase> samples) {}
    public record AdminProblem(ProblemContent problem, List<TestCase> tests) {}
    public record Draft(String sourceCode, Instant updatedAt) {}
    public record Form(String title, String statement, String topic, Difficulty difficulty,
                       String inputFormat, String outputFormat, String constraintsText,
                       int timeLimitMs, int memoryLimitMb, List<LanguageStarter> languages) {}
    private record Version(UUID id, UUID problemId, int version, String title, String statement,
                           String topic, Difficulty difficulty, String inputFormat, String outputFormat,
                           String constraintsText, int timeLimitMs, int memoryLimitMb, Status status, Instant createdAt) {}

    private static final RowMapper<Version> VERSION = (r,n) -> new Version(
            r.getObject("id", UUID.class),r.getObject("problem_id",UUID.class),r.getInt("version"),
            r.getString("title"),r.getString("statement"),r.getString("topic"),Difficulty.valueOf(r.getString("difficulty")),
            r.getString("input_format"),r.getString("output_format"),r.getString("constraints_text"),
            r.getInt("time_limit_ms"),r.getInt("memory_limit_mb"),Status.valueOf(r.getString("status")),
            r.getObject("created_at",OffsetDateTime.class).toInstant());
    private static final RowMapper<TestCase> TEST = (r,n) -> new TestCase(r.getObject("id",UUID.class),
            r.getInt("position"),r.getBoolean("sample"),r.getString("input_text"),r.getString("expected_output"));
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}
    private static ResponseStatusException conflict(String msg){return new ResponseStatusException(HttpStatus.CONFLICT,msg);}
    private static ResponseStatusException bad(String msg){return new ResponseStatusException(HttpStatus.BAD_REQUEST,msg);}

    private Version version(UUID id) {
        var rows = jdbc.query("select * from coding_problem_versions where id=?",VERSION,id);
        if(rows.isEmpty())throw missing();
        return rows.getFirst();
    }
    // All authoring mutations lock the family first, so append/publish/archive/case edits cannot race.
    private Version locked(UUID id) {
        var family = jdbc.queryForList("""
                select p.id from coding_problems p join coding_problem_versions v on v.problem_id=p.id
                where v.id=? for update of p
                """, UUID.class,id);
        if(family.isEmpty())throw missing();
        return version(id);
    }
    private Version draft(UUID id) {
        var v=locked(id);
        if(v.status()!=Status.DRAFT)throw conflict("Only a draft can be changed");
        return v;
    }
    private List<LanguageStarter> languages(UUID version) {
        return jdbc.query("select language,starter_code from coding_problem_languages where version_id=? order by language",
                (r,n)->new LanguageStarter(Language.valueOf(r.getString("language")),r.getString("starter_code")),version);
    }
    private List<TestCase> tests(UUID version, boolean onlySamples) {
        return jdbc.query("select id,position,sample,input_text,expected_output from coding_test_cases where version_id=?"+
                (onlySamples?" and sample=true":"")+" order by position",TEST,version);
    }
    private ProblemContent content(Version v, boolean solved) {
        return new ProblemContent(v.id(),v.problemId(),v.version(),v.title(),v.statement(),v.topic(),v.difficulty(),
                v.inputFormat(),v.outputFormat(),v.constraintsText(),v.timeLimitMs(),v.memoryLimitMb(),v.status(),
                solved,languages(v.id()),tests(v.id(),true));
    }
    private AdminProblem admin(Version v){return new AdminProblem(content(v,false),tests(v.id(),false));}

    private Page<ProblemSummary> list(UUID student, Difficulty difficulty, String topic, String search, Boolean solved, int page, int size) {
        if(page<0||page>5000||size<1||size>40)throw bad("Page outside supported range");
        if(topic!=null&&topic.length()>100||search!=null&&search.length()>160)throw bad("Filter too long");
        StringBuilder from = new StringBuilder(" from coding_problem_versions v");
        List<Object> args=new ArrayList<>();
        if(student!=null){
            from.append(" left join nano_activity a on a.student_id=? and a.kind='CODING' and a.source_id=v.problem_id where v.status='PUBLISHED'");
            args.add(student);
        }else from.append(" where 1=1");
        if(difficulty!=null){from.append(" and v.difficulty=?");args.add(difficulty.name());}
        if(topic!=null&&!topic.isBlank()){from.append(" and lower(v.topic)=lower(?)");args.add(topic.strip());}
        if(search!=null&&!search.isBlank()){from.append(" and (strpos(lower(v.title),lower(?))>0 or strpos(lower(v.topic),lower(?))>0)");args.add(search.strip());args.add(search.strip());}
        if(student!=null&&solved!=null)from.append(solved?" and a.source_id is not null":" and a.source_id is null");
        long total=jdbc.queryForObject("select count(*)"+from,Long.class,args.toArray());
        var params=new ArrayList<>(args);params.add(size);params.add((long)page*size);
        var data=jdbc.query("select v.*,"+(student==null?"false":"a.source_id is not null")+" as solved"+from+
                " order by v.created_at desc,v.id desc limit ? offset ?",
                (r,n)->{var v=VERSION.mapRow(r,n);return new ProblemSummary(v.id(),v.problemId(),v.version(),v.title(),v.topic(),
                        v.difficulty(),v.status(),r.getBoolean("solved"),v.createdAt());},params.toArray());
        return new PageImpl<>(data,PageRequest.of(page,size),total);
    }
    public Page<ProblemSummary> studentList(String email,Difficulty difficulty,String topic,String search,Boolean solved,int page,int size){
        return list(accounts.profile(email).id(),difficulty,topic,search,solved,page,size);
    }
    public Page<ProblemSummary> adminList(int page,int size){return list(null,null,null,null,null,page,size);}
    public List<String> topics(){
        return jdbc.queryForList("select distinct topic from coding_problem_versions where status='PUBLISHED' order by topic limit 250",String.class);
    }
    private Version published(UUID id){var v=version(id);if(v.status()!=Status.PUBLISHED)throw missing();return v;}
    public ProblemContent studentProblem(String email,UUID id){
        var v=published(id);
        boolean solved=Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from nano_activity where student_id=? and kind='CODING' and source_id=?)
                """,Boolean.class,accounts.profile(email).id(),v.problemId()));
        return content(v,solved);
    }
    public AdminProblem adminProblem(UUID id){return admin(version(id));}

    private void validateForm(Form f){
        if(f.languages().stream().map(LanguageStarter::language).distinct().count()!=f.languages().size())throw bad("Select unique languages");
    }
    private void replaceLanguages(UUID id,List<LanguageStarter> starters){
        jdbc.update("delete from coding_problem_languages where version_id=?",id);
        for(var starter:starters)jdbc.update("insert into coding_problem_languages(version_id,language,starter_code) values(?,?,?)",
                id,starter.language().name(),starter.starterCode());
    }
    private UUID insertVersion(UUID family,int number,Form f){
        UUID id=UUID.randomUUID();
        jdbc.update("""
                insert into coding_problem_versions(id,problem_id,version,title,statement,topic,difficulty,input_format,
                output_format,constraints_text,time_limit_ms,memory_limit_mb) values(?,?,?,?,?,?,?,?,?,?,?,?)
                """,id,family,number,f.title().strip(),f.statement(),f.topic().strip(),f.difficulty().name(),f.inputFormat(),
                f.outputFormat(),f.constraintsText(),f.timeLimitMs(),f.memoryLimitMb());
        replaceLanguages(id,f.languages());
        return id;
    }
    @Transactional
    public AdminProblem create(Form f){
        validateForm(f);UUID family=UUID.randomUUID();
        jdbc.update("insert into coding_problems(id) values(?)",family);
        return admin(version(insertVersion(family,1,f)));
    }
    @Transactional
    public AdminProblem update(UUID id,Form f){
        draft(id);validateForm(f);
        jdbc.update("""
                update coding_problem_versions set title=?,statement=?,topic=?,difficulty=?,input_format=?,output_format=?,
                constraints_text=?,time_limit_ms=?,memory_limit_mb=? where id=?
                """,f.title().strip(),f.statement(),f.topic().strip(),f.difficulty().name(),f.inputFormat(),f.outputFormat(),
                f.constraintsText(),f.timeLimitMs(),f.memoryLimitMb(),id);
        replaceLanguages(id,f.languages());
        return admin(version(id));
    }
    @Transactional
    public AdminProblem createRevision(UUID source){
        var v=locked(source);
        if(v.status()==Status.DRAFT)throw conflict("Edit the existing draft");
        if(Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from coding_problem_versions where problem_id=? and status='DRAFT')",Boolean.class,v.problemId())))
            throw conflict("This problem already has a draft revision");
        int next=jdbc.queryForObject("select max(version)+1 from coding_problem_versions where problem_id=?",Integer.class,v.problemId());
        var f=new Form(v.title(),v.statement(),v.topic(),v.difficulty(),v.inputFormat(),v.outputFormat(),v.constraintsText(),
                v.timeLimitMs(),v.memoryLimitMb(),languages(source));
        UUID id=insertVersion(v.problemId(),next,f);
        for(var t:tests(source,false))insertTest(id,t.position(),t.sample(),t.inputText(),t.expectedOutput());
        return admin(version(id));
    }
    private void insertTest(UUID id,int position,boolean sample,String input,String output){
        jdbc.update("insert into coding_test_cases(id,version_id,position,sample,input_text,expected_output) values(?,?,?,?,?,?)",
                UUID.randomUUID(),id,position,sample,input,output);
    }
    @Transactional
    public AdminProblem addTest(UUID id,boolean sample,String input,String output){
        var v=draft(id);
        var used=jdbc.queryForList("select position from coding_test_cases where version_id=?",Integer.class,id);
        int next=0;for(int i=1;i<=40;i++)if(!used.contains(i)){next=i;break;}
        if(next==0)throw bad("Maximum of 40 test cases per version");
        insertTest(id,next,sample,input,output);return admin(v);
    }
    @Transactional
    public AdminProblem removeTest(UUID id,UUID test){
        var v=draft(id);
        if(jdbc.update("delete from coding_test_cases where version_id=? and id=?",id,test)!=1)throw missing();
        return admin(v);
    }
    @Transactional
    public AdminProblem publish(UUID id){
        var v=draft(id);
        var cases=tests(id,false);
        if(languages(id).isEmpty()||cases.stream().noneMatch(TestCase::sample)||cases.stream().allMatch(TestCase::sample))
            throw bad("At least one language, sample test and hidden test are required");
        jdbc.update("update coding_problem_versions set status='ARCHIVED' where problem_id=? and status='PUBLISHED'",v.problemId());
        jdbc.update("update coding_problem_versions set status='PUBLISHED',published_at=clock_timestamp() where id=?",id);
        return admin(version(id));
    }
    @Transactional
    public AdminProblem archive(UUID id){
        var v=locked(id);
        if(v.status()!=Status.PUBLISHED)throw conflict("Only a published version may be archived");
        jdbc.update("update coding_problem_versions set status='ARCHIVED' where id=?",id);
        return admin(version(id));
    }

    private String starter(UUID id,Language language){
        var rows=jdbc.queryForList("select starter_code from coding_problem_languages where version_id=? and language=?",String.class,id,language.name());
        if(rows.isEmpty())throw missing();
        return rows.getFirst();
    }
    public Draft getDraft(String email,UUID id,Language language){
        published(id);String initial=starter(id,language);
        var rows=jdbc.query("select source_code,updated_at from coding_drafts where student_id=? and version_id=? and language=?",
                (r,n)->new Draft(r.getString("source_code"),r.getObject("updated_at",OffsetDateTime.class).toInstant()),
                accounts.profile(email).id(),id,language.name());
        return rows.isEmpty()?new Draft(initial,null):rows.getFirst();
    }
    @Transactional
    public Draft saveDraft(String email,UUID id,Language language,String source){
        var rows=jdbc.query("select * from coding_problem_versions where id=? for share",VERSION,id);
        if(rows.isEmpty()||rows.getFirst().status()!=Status.PUBLISHED)throw missing();
        starter(id,language);
        var student=accounts.profile(email).id();
        jdbc.update("""
                insert into coding_drafts(student_id,version_id,language,source_code) values(?,?,?,?)
                on conflict(student_id,version_id,language) do update set source_code=excluded.source_code,updated_at=clock_timestamp()
                """,student,id,language.name(),source);
        return getDraft(email,id,language);
    }
}
