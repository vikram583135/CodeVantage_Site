package com.codewintage.backend;

import com.codewintage.backend.account.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "app.judge.enabled=true","app.judge.isolation-verified=true",
    "app.judge.worker-token=ci-only-0123456789012345678901234567890123456789",
    "app.judge.reap-ms=600000"
})
@AutoConfigureMockMvc
class CodingSubmissionTests {
    private static final String WORKER="Bearer ci-only-0123456789012345678901234567890123456789";
    private static final String SUBMIT="/api/nano/coding/submissions";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountService accounts;
    @Autowired ObjectMapper json;
    record Member(String email,UUID id,MockHttpSession session){}
    record Problem(UUID family,UUID version){}

    Member member(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="Coding-test-password";
        accounts.create("Coding Test",email,password,role,role==Role.PRO?"Company":null,null);
        MvcResult res=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password))))
            .andExpect(status().isOk()).andReturn();
        return new Member(email,accounts.profile(email).id(),(MockHttpSession)res.getRequest().getSession(false));
    }

    Problem problem(){
        UUID family=UUID.randomUUID(),version=UUID.randomUUID();
        jdbc.update("insert into coding_problems(id) values(?)",family);
        jdbc.update("""
            insert into coding_problem_versions(id,problem_id,version,title,statement,topic,difficulty,
                input_format,output_format,constraints_text,time_limit_ms,memory_limit_mb,status,published_at)
            values(?,?,1,'Sum two numbers','Print their sum','Arrays','EASY',
                'Two integers','One integer','0 <= n <= 10',1000,128,'PUBLISHED',clock_timestamp())
            """,version,family);
        jdbc.update("""
            insert into coding_problem_languages(version_id,language,starter_code) values(?,'JAVA','class Main {}')
            """,version);
        jdbc.update("""
            insert into coding_test_cases(id,version_id,position,sample,input_text,expected_output)
            values(?,?,2,false,'PRIVATE-HIDDEN','PRIVATE-ANSWER'),(?,?,1,true,'1 2','3')
            """,UUID.randomUUID(),version,UUID.randomUUID(),version);
        return new Problem(family,version);
    }

    JsonNode body(MvcResult result)throws Exception{return json.readTree(result.getResponse().getContentAsString());}
    String submitPayload(UUID version,UUID request,String source)throws Exception{
        return json.writeValueAsString(Map.of("versionId",version,"language","JAVA","source",source,"requestId",request));
    }

    JsonNode submit(Member member,Problem problem,UUID request,String source)throws Exception{
        return body(mvc.perform(post(SUBMIT).session(member.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(submitPayload(problem.version(),request,source))).andExpect(status().isCreated()).andReturn());
    }

    JsonNode claim()throws Exception{
        return body(mvc.perform(post("/api/judge/claim").header("Authorization",WORKER).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("workerId","ci-worker","languages",List.of("JAVA")))))
            .andExpect(status().isOk()).andReturn()).path("job");
    }

    String resultPayload(JsonNode job,String verdict,int passed)throws Exception{
        return json.writeValueAsString(Map.of("submissionId",job.path("submissionId").asText(),
            "leaseToken",job.path("leaseToken").asText(),"verdict",verdict,"passedTests",passed,"runtimeMs",15));
    }

    void finish(JsonNode job,String verdict,int passed,String expected)throws Exception{
        mvc.perform(post("/api/judge/result").header("Authorization",WORKER).contentType(MediaType.APPLICATION_JSON)
            .content(resultPayload(job,verdict,passed))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(expected));
    }

    @Test void queueOwnershipLeaseIdempotencyAndAcceptedActivity()throws Exception{
        var student=member(Role.NANO);var other=member(Role.NANO);var pro=member(Role.PRO);var admin=member(Role.ADMIN);
        var problem=problem();UUID request=UUID.randomUUID();
        String source="public class Main { public static void main(String[] args){} }";
        mvc.perform(get("/api/judge/health")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/judge/health").header("Authorization",WORKER)).andExpect(status().isOk())
            .andExpect(jsonPath("$.runtimeVersion").value("java25-v1"));
        mvc.perform(post("/api/judge/claim").header("Authorization","Bearer wrong").contentType(MediaType.APPLICATION_JSON)
            .content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(post(SUBMIT).session(student.session()).contentType(MediaType.APPLICATION_JSON)
            .content(submitPayload(problem.version(),request,source))).andExpect(status().isForbidden());
        mvc.perform(post(SUBMIT).session(pro.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(submitPayload(problem.version(),request,source))).andExpect(status().isForbidden());
        var first=submit(student,problem,request,source);
        var same=submit(student,problem,request,source);
        assertEquals(first.path("id").asText(),same.path("id").asText());
        assertEquals("QUEUED",first.path("status").asText());
        mvc.perform(post(SUBMIT).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(submitPayload(problem.version(),request,"different"))).andExpect(status().isConflict());
        mvc.perform(get(SUBMIT).session(student.session()).param("versionId",problem.version().toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(content().string(not(containsString("PRIVATE-HIDDEN"))))
            .andExpect(content().string(not(containsString("PRIVATE-ANSWER"))))
            .andExpect(content().string(not(containsString("leaseToken"))));
        mvc.perform(get(SUBMIT).session(other.session()).param("versionId",problem.version().toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get(SUBMIT+"/"+first.path("id").asText()).session(other.session())).andExpect(status().isNotFound());
        mvc.perform(get(SUBMIT+"/"+first.path("id").asText()).session(student.session()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.source").value(source));

        var job=claim();
        assertEquals(first.path("id").asText(),job.path("submissionId").asText());
        assertEquals("1 2",job.path("tests").get(0).path("input").asText());
        assertEquals("PRIVATE-HIDDEN",job.path("tests").get(1).path("input").asText());
        assertTrue(claim().isNull()); // the active lease cannot be claimed by another worker
        mvc.perform(post("/api/judge/renew").header("Authorization",WORKER).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("submissionId",job.path("submissionId").asText(),
                "leaseToken",job.path("leaseToken").asText(),"phase","TESTING"))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.renewed").value(true));
        mvc.perform(get(SUBMIT+"/"+first.path("id").asText()).session(student.session()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.submission.status").value("TESTING"));

        mvc.perform(post("/api/judge/result").header("Authorization",WORKER).contentType(MediaType.APPLICATION_JSON)
            .content(resultPayload(job,"ACCEPTED",1))).andExpect(status().isBadRequest());
        jdbc.update("update coding_submissions set lease_expires_at=clock_timestamp()-interval '1 second' where id=?",
            UUID.fromString(job.path("submissionId").asText()));
        mvc.perform(post("/api/judge/result").header("Authorization",WORKER).contentType(MediaType.APPLICATION_JSON)
            .content(resultPayload(job,"ACCEPTED",2))).andExpect(status().isConflict());
        var renewedJob=claim();
        assertEquals(job.path("submissionId").asText(),renewedJob.path("submissionId").asText());
        assertNotEquals(job.path("leaseToken").asText(),renewedJob.path("leaseToken").asText());
        mvc.perform(post("/api/judge/result").header("Authorization",WORKER).contentType(MediaType.APPLICATION_JSON)
            .content(resultPayload(job,"ACCEPTED",2))).andExpect(status().isConflict());
        finish(renewedJob,"ACCEPTED",2,"ACCEPTED");
        finish(renewedJob,"ACCEPTED",2,"ACCEPTED"); // duplicate result is harmless
        mvc.perform(get(SUBMIT+"/"+first.path("id").asText()).session(student.session()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.submission.status").value("ACCEPTED"));

        var second=submit(student,problem,UUID.randomUUID(),source);
        var third=submit(student,problem,UUID.randomUUID(),source);
        mvc.perform(post(SUBMIT).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(submitPayload(problem.version(),UUID.randomUUID(),source))).andExpect(status().isTooManyRequests());
        mvc.perform(get("/api/admin/coding/queue").session(student.session())).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/coding/queue").session(admin.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.queued").value(2));
        finish(claim(),"ACCEPTED",2,"ACCEPTED");
        finish(claim(),"WRONG_ANSWER",1,"WRONG_ANSWER");
        assertNotEquals(second.path("id").asText(),third.path("id").asText());
        assertEquals(1L,jdbc.queryForObject("""
            select count(*) from nano_activity where student_id=? and kind='CODING' and source_id=?
            """,Long.class,student.id(),problem.family()));
        mvc.perform(get("/api/nano/learning/activity").session(student.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalActivities").value(1));

        // Infrastructure errors are retried a bounded number of times, not marked as student failure.
        submit(student,problem,UUID.randomUUID(),source);
        finish(claim(),"SYSTEM_ERROR",0,"QUEUED");
        finish(claim(),"SYSTEM_ERROR",0,"QUEUED");
        finish(claim(),"SYSTEM_ERROR",0,"SYSTEM_ERROR");
        assertTrue(claim().isNull());
    }
}
