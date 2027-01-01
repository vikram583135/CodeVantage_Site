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
class CertificateTests {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AccountService accounts;
    @Autowired LearningService learning;@Autowired LearningProgressService progress;@Autowired QuizService quizzes;
    record TestAccount(String email,MockHttpSession session){}
    TestAccount account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="certificate-test-password";
        accounts.create("Certificate Learner",email,password,role,null,null);
        var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
        return new TestAccount(email,(MockHttpSession)result.getRequest().getSession(false));
    }
    @Test void certificatesRequireRealCompletionAreVerifiableAndRevocable()throws Exception{
        var student=account(Role.NANO);var other=account(Role.NANO);var admin=account(Role.ADMIN);
        var t=learning.create("Certificate Track","Test course","Java",LearningService.Level.BEGINNER);
        var m=learning.addModule(t.id(),"Module",null).modules().getFirst();var l=learning.addLesson(t.id(),m.id(),"Lesson","Content").modules().getFirst().lessons().getFirst();
        learning.publish(t.id());learning.enroll(student.email(),t.id());
        var q=quizzes.create(t.id(),"Assessment",70).quiz();var question=quizzes.addQuestion(q.id(),"Choose A",List.of("A","B","C","D"),0).questions().getFirst();quizzes.publish(q.id());
        String path="/api/nano/learning/tracks/"+t.id()+"/certificate";
        mvc.perform(post(path).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"publicConsent\":false}")).andExpect(status().isBadRequest());
        mvc.perform(post(path).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"publicConsent\":true}")).andExpect(status().isConflict());
        mvc.perform(post(path).session(other.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"publicConsent\":true}")).andExpect(status().isNotFound());
        progress.complete(student.email(),l.id());mvc.perform(post(path).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"publicConsent\":true}")).andExpect(status().isConflict());
        quizzes.submit(student.email(),q.id(),UUID.randomUUID(),Map.of(question.id(),0));
        var issued=mvc.perform(post(path).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"publicConsent\":true}")).andExpect(status().isCreated()).andReturn();
        var value=json.readTree(issued.getResponse().getContentAsString());String id=value.get("id").asText(),code=value.get("code").asText();
        mvc.perform(post(path).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"publicConsent\":true}")).andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(code));
        String verify="/api/academy/certificates/"+code;
        mvc.perform(get(verify)).andExpect(status().isOk()).andExpect(jsonPath("$.studentName").value("Certificate Learner"))
            .andExpect(jsonPath("$.revoked").value(false)).andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.studentId").doesNotExist());
        String revoke="/api/admin/learning/certificates/"+id+"/revoke";
        mvc.perform(post(revoke).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Test\"}")).andExpect(status().isForbidden());
        mvc.perform(post(revoke).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Test revocation\"}")).andExpect(status().isNoContent());
        mvc.perform(get(verify)).andExpect(status().isOk()).andExpect(jsonPath("$.revoked").value(true)).andExpect(jsonPath("$.revocationReason").doesNotExist());
    }
}
