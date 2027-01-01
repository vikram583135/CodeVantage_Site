package com.codewintage.backend;
import com.codewintage.backend.account.*;
import com.codewintage.backend.learning.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class LearningProgressTests {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AccountService accounts;@Autowired LearningService learning;@Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    record TestAccount(String email,MockHttpSession session){}
    TestAccount account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="progress-test-password";
        accounts.create("Progress Test",email,password,role,role==Role.PRO?"Test Company":null,null);
        var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
        return new TestAccount(email,(MockHttpSession)result.getRequest().getSession(false));
    }
    @Test void completionIsPrivateIdempotentAndCalculatesProgress()throws Exception{
        var student=account(Role.NANO);var other=account(Role.NANO);var admin=account(Role.ADMIN);
        var track=learning.create("Progress course","Two lessons","Java",LearningService.Level.BEGINNER);
        var module=learning.addModule(track.id(),"Intro",null).modules().getFirst();
        learning.addLesson(track.id(),module.id(),"First","First content");
        var outline=learning.addLesson(track.id(),module.id(),"Second","Second content");
        var lessons=outline.modules().getFirst().lessons();
        learning.publish(track.id());learning.enroll(student.email(),track.id());
        String path="/api/nano/learning/lessons/"+lessons.getFirst().id()+"/complete";
        mvc.perform(post(path).session(other.session()).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(path).session(student.session()).with(csrf())).andExpect(status().isOk())
            .andExpect(jsonPath("$.percentage").value(50)).andExpect(jsonPath("$.completedLessons").value(1));
        mvc.perform(post(path).session(student.session()).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.completedLessons").value(1));
        mvc.perform(post("/api/nano/learning/lessons/"+lessons.get(1).id()+"/complete").session(student.session()).with(csrf()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.percentage").value(100));
        mvc.perform(get("/api/nano/learning/progress").session(student.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].progress.percentage").value(100));
        mvc.perform(get("/api/nano/learning/progress").session(other.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/admin/learning/progress").session(student.session())).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/learning/progress").session(admin.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
    }

    @Test void meaningfulActivityIsPrivateAndArticleTimeIsRequired()throws Exception{
        var student=account(Role.NANO);var other=account(Role.NANO);var pro=account(Role.PRO);
        var track=learning.create("Activity course","Study articles and videos","Java",LearningService.Level.BEGINNER);
        var module=learning.addModule(track.id(),"Intro",null).modules().getFirst();
        learning.addLesson(track.id(),module.id(),"Read","Read this article",LearningService.Format.ARTICLE,null,null);
        var updated=learning.addLesson(track.id(),module.id(),"Watch","Watch this video",LearningService.Format.VIDEO,"https://www.youtube.com/watch?v=example",60);
        var article=updated.modules().getFirst().lessons().getFirst().id();
        var video=updated.modules().getFirst().lessons().get(1).id();
        learning.publish(track.id());learning.enroll(student.email(),track.id());
        String prefix="/api/nano/learning/lessons/";
        mvc.perform(post(prefix+article+"/complete").session(student.session()).with(csrf())).andExpect(status().isConflict());
        mvc.perform(post(prefix+article+"/engagement").session(other.session()).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(prefix+article+"/engagement").session(student.session()).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.seconds").value(0));
        jdbc.update("update lesson_engagement set seconds=10 where student_id=? and lesson_id=?",accounts.profile(student.email()).id(),article);
        mvc.perform(post(prefix+article+"/complete").session(student.session()).with(csrf())).andExpect(status().isOk());
        mvc.perform(post(prefix+article+"/complete").session(student.session()).with(csrf())).andExpect(status().isOk());
        mvc.perform(post(prefix+video+"/complete").session(student.session()).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/nano/learning/activity").session(student.session())).andExpect(status().isOk()).andExpect(jsonPath("$.totalActivities").value(2)).andExpect(jsonPath("$.currentStreak").value(1)).andExpect(jsonPath("$.days.length()").value(365));
        mvc.perform(get("/api/nano/learning/activity").session(other.session())).andExpect(status().isOk()).andExpect(jsonPath("$.totalActivities").value(0));
        mvc.perform(get("/api/nano/learning/activity").session(pro.session())).andExpect(status().isForbidden());
    }

    @Test void streaksUseCalendarDaysAndRespectGaps()throws Exception{
        var student=account(Role.NANO);UUID id=accounts.profile(student.email()).id();
        String path="/api/nano/learning/activity";
        mvc.perform(post(path+"/timezone").session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"timezone\":\"Not/AZone\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(path+"/timezone").session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"timezone\":\"UTC\"}")).andExpect(status().isOk());
        var today=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        for(int offset:new int[]{6,5,4,1,0}){
            jdbc.update("insert into nano_activity(student_id,kind,source_id,occurred_at) values (?,'QUIZ',?,?)",id,UUID.randomUUID(),today.minusDays(offset).atTime(12,0).atOffset(java.time.ZoneOffset.UTC));
        }
        mvc.perform(get(path).session(student.session())).andExpect(status().isOk()).andExpect(jsonPath("$.currentStreak").value(2)).andExpect(jsonPath("$.longestStreak").value(3)).andExpect(jsonPath("$.activeDays").value(5));
    }
}
