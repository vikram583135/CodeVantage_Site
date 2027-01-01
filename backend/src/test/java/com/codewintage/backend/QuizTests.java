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
class QuizTests {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AccountService accounts;@Autowired LearningService learning;
    record TestAccount(String email,MockHttpSession session){}
    TestAccount account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="assessment-test-password";
        accounts.create("Quiz Test",email,password,role,null,null);
        var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
        return new TestAccount(email,(MockHttpSession)result.getRequest().getSession(false));
    }
    @Test void serverGradesWithoutLeakingAnswersAndPreventsCrossStudentAccess()throws Exception{
        var student=account(Role.NANO);var other=account(Role.NANO);var admin=account(Role.ADMIN);
        var track=learning.create("Assessment track","Quiz course","Java",LearningService.Level.BEGINNER);
        var module=learning.addModule(track.id(),"Intro",null).modules().getFirst();learning.addLesson(track.id(),module.id(),"Lesson","Lesson content");
        learning.publish(track.id());learning.enroll(student.email(),track.id());
        String root="/api/admin/learning/quizzes";
        var created=mvc.perform(post(root).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("trackId",track.id(),"title","Java basics","passPercent",75))))
            .andExpect(status().isCreated()).andReturn();
        String quiz=json.readTree(created.getResponse().getContentAsString()).get("quiz").get("id").asText(),path=root+"/"+quiz;
        mvc.perform(post(path+"/publish").session(admin.session()).with(csrf())).andExpect(status().isBadRequest());
        String question=json.writeValueAsString(Map.of("prompt","What runs Java bytecode?","options",List.of("CPU","JVM","HTML","CSS"),"correctIndex",1));
        var q=mvc.perform(post(path+"/questions").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(question))
            .andExpect(status().isCreated()).andReturn();
        String questionId=json.readTree(q.getResponse().getContentAsString()).get("questions").get(0).get("id").asText();
        String studentPath="/api/nano/learning/quizzes/"+quiz;
        mvc.perform(get(studentPath).session(student.session())).andExpect(status().isNotFound());
        mvc.perform(post(path+"/publish").session(admin.session()).with(csrf())).andExpect(status().isOk());
        mvc.perform(get(studentPath).session(student.session())).andExpect(status().isOk()).andExpect(jsonPath("$.questions[0].correctIndex").doesNotExist());
        mvc.perform(get(studentPath).session(other.session())).andExpect(status().isNotFound());
        UUID submission=UUID.randomUUID();
        String input=json.writeValueAsString(Map.of("submissionId",submission,"answers",Map.of(questionId,1)));
        mvc.perform(post(studentPath+"/attempts").session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(input))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.scorePercent").value(100)).andExpect(jsonPath("$.passed").value(true));
        mvc.perform(post(studentPath+"/attempts").session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(input))
            .andExpect(status().isCreated());
        mvc.perform(get("/api/nano/learning/quizzes").session(student.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].recentAttempts.length()").value(1));
        mvc.perform(post(studentPath+"/attempts").session(other.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isNotFound());
    }
}
