package com.codewintage.backend;
import com.codewintage.backend.account.*;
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
class LearningTests {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AccountService accounts;
    MockHttpSession account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="learning-test-password";
        accounts.create("Learning Test",email,password,role,role==Role.PRO?"Test Company":null,null);
        var r=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
        return (MockHttpSession)r.getRequest().getSession(false);
    }
    @Test void publicationAndEnrollmentProtectLessonContent()throws Exception{
        var admin=account(Role.ADMIN);var student=account(Role.NANO);var other=account(Role.NANO);var pro=account(Role.PRO);
        String create="/api/admin/learning/tracks";
        String input="{\"title\":\"Java Foundations\",\"description\":\"Learn the language\",\"category\":\"Backend\",\"level\":\"BEGINNER\"}";
        mvc.perform(post(create).session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isForbidden());
        var draft=mvc.perform(post(create).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isCreated()).andReturn();
        String id=json.readTree(draft.getResponse().getContentAsString()).get("id").asText(),path=create+"/"+id;
        mvc.perform(get("/api/academy/tracks/"+id)).andExpect(status().isNotFound());
        mvc.perform(post(path+"/publish").session(admin).with(csrf())).andExpect(status().isBadRequest());
        var module=mvc.perform(post(path+"/modules").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"First module\"}")).andExpect(status().isCreated()).andReturn();
        String moduleId=json.readTree(module.getResponse().getContentAsString()).get("modules").get(0).get("id").asText();
        var lesson=mvc.perform(post(path+"/modules/"+moduleId+"/lessons").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"Hello Java\",\"body\":\"A private lesson body.\"}")).andExpect(status().isCreated()).andReturn();
        String lessonId=json.readTree(lesson.getResponse().getContentAsString()).get("modules").get(0).get("lessons").get(0).get("id").asText();
        mvc.perform(post(path+"/publish").session(admin).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.published").value(true));
        mvc.perform(get("/api/academy/tracks/"+id)).andExpect(status().isOk()).andExpect(jsonPath("$.modules[0].lessons[0].body").doesNotExist());
        mvc.perform(get("/api/nano/learning/lessons/"+lessonId).session(student)).andExpect(status().isNotFound());
        mvc.perform(post("/api/nano/learning/tracks/"+id+"/enroll").session(pro).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/nano/learning/tracks/"+id+"/enroll").session(student).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/nano/learning/tracks/"+id+"/enroll").session(student).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/nano/learning/tracks").session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/nano/learning/lessons/"+lessonId).session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.body").value("A private lesson body."));
        mvc.perform(get("/api/nano/learning/lessons/"+lessonId).session(other)).andExpect(status().isNotFound());
    }
}
