package com.codewintage.backend.learning.coding;

import com.codewintage.backend.account.AccountService;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CodingSubmissionService {
    private final JdbcTemplate jdbc;
    private final AccountService accounts;
    private final JudgeSettings judge;
    private static final int MAX_SOURCE_BYTES=32768, MAX_GLOBAL_PENDING=200, MAX_USER_PENDING=2, MAX_PER_MINUTE=10;
    private static final int LEASE_SECONDS=120, MAX_ATTEMPTS=3;

    public CodingSubmissionService(JdbcTemplate jdbc,AccountService accounts,JudgeSettings judge){
        this.jdbc=jdbc;
        this.accounts=accounts;
        this.judge=judge;
    }

    public enum Verdict { ACCEPTED, WRONG_ANSWER, COMPILATION_ERROR, RUNTIME_ERROR,
        TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, OUTPUT_LIMIT_EXCEEDED, SYSTEM_ERROR }
    public enum Phase { COMPILING, TESTING }
    public record Configuration(boolean enabled,List<String> languages){}
    public record Submission(UUID id,UUID versionId,UUID problemId,String language,String runtimeVersion,
        String status,Integer passedTests,int totalTests,Long runtimeMs,Long memoryKb,Instant createdAt,Instant updatedAt){}
    public record SubmissionDetail(Submission submission,String source){}
    private record Stored(Submission summary,UUID studentId,String source,UUID leaseToken,boolean activeLease,int attempts){}
    private record Limits(UUID problemId,int timeLimitMs,int memoryLimitMb){}
    public record Case(String input,String expectedOutput){}
    public record Job(UUID submissionId,UUID leaseToken,String language,String runtimeVersion,String source,
        int timeLimitMs,int memoryLimitMb,List<Case> tests){}
    public record Claim(Job job){}
    public record Renewal(boolean renewed){}
    public record Result(String status){}
    public record JudgeReady(boolean enabled,List<String> languages,String runtimeVersion,int leaseSeconds){}
    public record QueueStatus(boolean enabled,long queued,long running,long failed,Long oldestQueuedSeconds){}

    private static final String SELECT="""
        select s.*,v.problem_id,coalesce(s.lease_expires_at>clock_timestamp(),false) as active_lease
        from coding_submissions s join coding_problem_versions v on v.id=s.version_id
        """;

    private Stored stored(ResultSet r,int n)throws SQLException{
        var summary=new Submission(r.getObject("id",UUID.class),r.getObject("version_id",UUID.class),
            r.getObject("problem_id",UUID.class),r.getString("language"),r.getString("runtime_version"),
            r.getString("status"),r.getObject("passed_tests",Integer.class),r.getInt("total_tests"),
            r.getObject("runtime_ms",Long.class),r.getObject("memory_kb",Long.class),
            r.getObject("created_at",OffsetDateTime.class).toInstant(),r.getObject("updated_at",OffsetDateTime.class).toInstant());
        return new Stored(summary,r.getObject("student_id",UUID.class),r.getString("source_code"),
            r.getObject("lease_token",UUID.class),r.getBoolean("active_lease"),r.getInt("attempts"));
    }

    public Configuration configuration(){return new Configuration(judge.enabled(),judge.languages());}
    public JudgeReady workerHealth(){judge.requireEnabled();return new JudgeReady(true,judge.languages(),judge.runtimeVersion(),LEASE_SECONDS);}

    private Limits limits(UUID version,String language,boolean published){
        var rows=jdbc.query("""
            select v.problem_id,v.time_limit_ms,v.memory_limit_mb from coding_problem_versions v
            join coding_problem_languages l on l.version_id=v.id
            where v.id=? and l.language=?
            """+(published?" and v.status='PUBLISHED' for share of v":""),(r,n)->new Limits(
                r.getObject("problem_id",UUID.class),r.getInt("time_limit_ms"),r.getInt("memory_limit_mb")),version,language);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Problem version or language not available");
        return rows.getFirst();
    }

    private Stored find(UUID id,boolean lock){
        var rows=jdbc.query(SELECT+" where s.id=?"+(lock?" for update of s":""),this::stored,id);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Submission not found");
        return rows.getFirst();
    }

    private List<Case> cases(UUID version){
        return jdbc.query("""
            select input_text,expected_output from coding_test_cases where version_id=?
            order by sample desc,position asc
            """,(r,n)->new Case(r.getString("input_text"),r.getString("expected_output")),version);
    }

    private long count(String query,Object... parameters){return jdbc.queryForObject(query,Long.class,parameters);}

    @Transactional
    public Submission submit(String email,UUID version,String language,String source,UUID requestId){
        UUID student=accounts.profile(email).id();
        if(source.isBlank()||source.getBytes(StandardCharsets.UTF_8).length>MAX_SOURCE_BYTES)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Submission exceeds source limit");

        // Serialize submissions, including capacity checks, across server instances.
        jdbc.queryForObject("select id from coding_submission_guard where id=1 for update",Integer.class);
        var existing=jdbc.query(SELECT+" where s.student_id=? and s.request_id=?",this::stored,student,requestId);
        if(!existing.isEmpty()){
            var previous=existing.getFirst();
            if(!previous.summary().versionId().equals(version)||!previous.summary().language().equals(language)
                    ||!previous.source().equals(source))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Request ID already refers to different source");
            return previous.summary();
        }

        judge.requireEnabled();
        if(!judge.languages().contains(language))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Runtime not available");
        limits(version,language,true);
        long tests=count("select count(*) from coding_test_cases where version_id=?",version);
        if(tests<1||tests>40)throw new ResponseStatusException(HttpStatus.CONFLICT,"Problem test configuration unavailable");
        expireJobs();
        String pending="status in ('QUEUED','COMPILING','TESTING')";
        if(count("select count(*) from coding_submissions where "+pending)>=MAX_GLOBAL_PENDING)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Judge queue is full");
        if(count("select count(*) from coding_submissions where student_id=? and "+pending,student)>=MAX_USER_PENDING)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Wait for an active submission");
        if(count("select count(*) from coding_submissions where student_id=? and created_at>clock_timestamp()-interval '1 minute'",student)>=MAX_PER_MINUTE)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Submission rate limit");
        UUID id=UUID.randomUUID();
        jdbc.update("""
            insert into coding_submissions(id,student_id,version_id,language,runtime_version,request_id,source_code,total_tests)
            values(?,?,?,?,?,?,?,?)
            """,id,student,version,language,judge.runtimeVersion(),requestId,source,(int)tests);
        return find(id,false).summary();
    }

    @Transactional(readOnly=true)
    public Page<Submission> history(String email,UUID version,int page,int size){
        UUID student=accounts.profile(email).id();
        var pageable=PageRequest.of(Math.max(0,page),Math.max(1,Math.min(30,size)));
        var rows=jdbc.query(SELECT+"""
            where s.student_id=? and s.version_id=? order by s.created_at desc,s.id desc limit ? offset ?
            """,this::stored,student,version,pageable.getPageSize(),pageable.getOffset());
        long total=count("select count(*) from coding_submissions where student_id=? and version_id=?",student,version);
        return new PageImpl<>(rows.stream().map(Stored::summary).toList(),pageable,total);
    }

    @Transactional(readOnly=true)
    public SubmissionDetail detail(String email,UUID id){
        var submission=find(id,false);
        if(!submission.studentId().equals(accounts.profile(email).id()))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Submission not found");
        return new SubmissionDetail(submission.summary(),submission.source());
    }

    @Scheduled(fixedDelayString="${app.judge.reap-ms:30000}")
    @Transactional
    public void expireJobs(){
        // Expired or repeatedly failed infrastructure leases must never leave a permanent slot occupied.
        jdbc.update("""
            update coding_submissions set status='SYSTEM_ERROR',passed_tests=0,worker_id=null,lease_token=null,
                lease_expires_at=null,updated_at=clock_timestamp()
            where (status='QUEUED' and created_at<clock_timestamp()-interval '30 minutes')
                 or (status in ('COMPILING','TESTING') and lease_expires_at<=clock_timestamp()
                     and (attempts>=? or created_at<clock_timestamp()-interval '30 minutes'))
            """,MAX_ATTEMPTS);
        jdbc.update("""
            update coding_submissions set status='QUEUED',worker_id=null,lease_token=null,
                lease_expires_at=null,updated_at=clock_timestamp()
            where status in ('COMPILING','TESTING') and lease_expires_at<=clock_timestamp() and attempts<?
            """,MAX_ATTEMPTS);
    }

    @Transactional
    public Claim claim(String workerId,List<String> languages){
        judge.requireEnabled();
        if(!languages.contains("JAVA"))return new Claim(null);
        expireJobs();
        var ids=jdbc.query("""
            select id from coding_submissions where status='QUEUED' and language='JAVA'
                and runtime_version=? and attempts<? order by created_at,id limit 1 for update skip locked
            """,(r,n)->r.getObject("id",UUID.class),judge.runtimeVersion(),MAX_ATTEMPTS);
        if(ids.isEmpty())return new Claim(null);
        UUID id=ids.getFirst(),token=UUID.randomUUID();
        var current=find(id,false);
        var problem=limits(current.summary().versionId(),current.summary().language(),false);
        var tests=cases(current.summary().versionId());
        if(tests.size()!=current.summary().totalTests()){
            jdbc.update("""
                update coding_submissions set status='SYSTEM_ERROR',passed_tests=0,updated_at=clock_timestamp()
                 where id=?
                """,id);
            return new Claim(null);
        }
        jdbc.update("""
            update coding_submissions set status='COMPILING',attempts=attempts+1,
                worker_id=?,lease_token=?,lease_expires_at=clock_timestamp()+(? * interval '1 second'),
                updated_at=clock_timestamp() where id=?
            """,workerId,token,LEASE_SECONDS,id);
        return new Claim(new Job(id,token,current.summary().language(),current.summary().runtimeVersion(),
            current.source(),problem.timeLimitMs(),problem.memoryLimitMb(),tests));
    }

    @Transactional
    public Renewal renew(UUID id,UUID token,Phase phase){
        judge.requireEnabled();
        int changed=jdbc.update("""
            update coding_submissions set lease_expires_at=clock_timestamp()+(? * interval '1 second'),
                status=case when ? then 'TESTING' else status end,updated_at=clock_timestamp()
            where id=? and lease_token=? and status in ('COMPILING','TESTING') and lease_expires_at>clock_timestamp()
            """,LEASE_SECONDS,phase==Phase.TESTING,id,token);
        if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Lease is no longer active");
        return new Renewal(true);
    }

    @Transactional
    public Result result(UUID id,UUID token,Verdict verdict,int passed,Long runtimeMs,Long memoryKb){
        judge.requireEnabled();
        var stored=find(id,true);
        var submission=stored.summary();
        if(!Objects.equals(token,stored.leaseToken()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Invalid submission lease");
        if(!Set.of("COMPILING","TESTING").contains(submission.status())){
            if(submission.status().equals(verdict.name())&&Objects.equals(submission.passedTests(),passed)
                    &&Objects.equals(submission.runtimeMs(),runtimeMs)&&Objects.equals(submission.memoryKb(),memoryKb))
                return new Result(submission.status());   // Safe exact result retry after response loss.
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Result already finalized");
        }
        if(!stored.activeLease())throw new ResponseStatusException(HttpStatus.CONFLICT,"Lease expired");
        if(passed<0||passed>submission.totalTests()||(verdict==Verdict.ACCEPTED&&passed!=submission.totalTests())
                ||(verdict==Verdict.COMPILATION_ERROR&&passed!=0)
                ||(verdict!=Verdict.ACCEPTED&&verdict!=Verdict.SYSTEM_ERROR&&passed==submission.totalTests()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid number of passed tests");

        if(verdict==Verdict.SYSTEM_ERROR&&stored.attempts()<MAX_ATTEMPTS){
            int changed=jdbc.update("""
                update coding_submissions set status='QUEUED',worker_id=null,lease_token=null,
                    lease_expires_at=null,updated_at=clock_timestamp() where id=? and lease_expires_at>clock_timestamp()
                """,id);
            if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Lease expired");
            return new Result("QUEUED");
        }

        // Lock protects the verdict and activity write as one transaction; final token permits exact duplicate results only.
        // An expiry predicate protects against a result arriving after the lease was read but before it was persisted.
        int changed=jdbc.update("""
            update coding_submissions set status=?,passed_tests=?,runtime_ms=?,memory_kb=?,
                lease_expires_at=null,updated_at=clock_timestamp()
            where id=? and lease_token=? and lease_expires_at>clock_timestamp()
            """,verdict.name(),passed,runtimeMs,memoryKb,id,token);
        if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Lease expired");
        if(verdict==Verdict.ACCEPTED)jdbc.update("""
            insert into nano_activity(student_id,kind,source_id,occurred_at)
            values(?,'CODING',?,clock_timestamp()) on conflict do nothing
            """,stored.studentId(),submission.problemId());
        return new Result(verdict.name());
    }

    @Transactional(readOnly=true)
    public QueueStatus queueStatus(){
        long queued=count("select count(*) from coding_submissions where status='QUEUED'");
        long running=count("select count(*) from coding_submissions where status in ('COMPILING','TESTING')");
        long failed=count("select count(*) from coding_submissions where status='SYSTEM_ERROR'");
        Long oldest=jdbc.queryForObject("""
            select greatest(0,extract(epoch from clock_timestamp()-min(created_at))::bigint)
            from coding_submissions where status='QUEUED'
            """,Long.class);
        return new QueueStatus(judge.enabled(),queued,running,failed,queued==0?null:oldest);
    }
}
