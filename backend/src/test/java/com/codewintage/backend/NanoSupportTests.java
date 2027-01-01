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
class NanoSupportTests {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AccountService accounts;@Autowired LearningService learning;
    record TestAccount(String email,MockHttpSession session){}
    TestAccount account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="nano-support-password";
        accounts.create("Nano Support",email,password,role,null,null);
        var r=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
        return new TestAccount(email,(MockHttpSession)r.getRequest().getSession(false));
    }
    @Test void resourcesAndApplicationsAreAccessControlled()throws Exception{
        var student=account(Role.NANO);var other=account(Role.NANO);var admin=account(Role.ADMIN);
        var track=learning.create("Resource course","Test resource","Java",LearningService.Level.BEGINNER);
        var module=learning.addModule(track.id(),"Intro",null).modules().getFirst();learning.addLesson(track.id(),module.id(),"Lesson","Body");learning.publish(track.id());learning.enroll(student.email(),track.id());
        String resources="/api/admin/learning/resources";
        String input=json.writeValueAsString(Map.of("trackId",track.id(),"title","Java reference","url","https://example.test/java","kind","REFERENCE"));
        var created=mvc.perform(post(resources).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isCreated()).andReturn();
        String id=json.readTree(created.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get("/api/nano/learning/resources").session(student.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(post(resources+"/"+id+"/visibility").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"published\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/nano/learning/resources").session(student.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].title").value("Java reference"));
        mvc.perform(get("/api/nano/learning/resources").session(other.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(post(resources).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Bad\",\"url\":\"javascript:alert(1)\",\"kind\":\"ARTICLE\"}")).andExpect(status().isBadRequest());
        String trackPath="/api/admin/learning/tracks/"+track.id()+"/archive";
        mvc.perform(post(trackPath).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"archived\":true}")).andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get("/api/academy/tracks/"+track.id())).andExpect(status().isNotFound());
        mvc.perform(post("/api/nano/learning/tracks/"+track.id()+"/enroll").session(other.session()).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/nano/learning/tracks").session(student.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].archived").value(true));
        mvc.perform(post(trackPath).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"archived\":false}")).andExpect(status().isOk());
        mvc.perform(get("/api/academy/tracks/"+track.id())).andExpect(status().isOk());
        String paths="/api/admin/learning/opportunities";
        var draft=mvc.perform(post(paths).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Developer intern\",\"organization\":\"CodeWINtage\",\"description\":\"Internal supervised project\"}")).andExpect(status().isCreated()).andReturn();
        String opportunity=json.readTree(draft.getResponse().getContentAsString()).get("id").asText();
        String apply="/api/nano/learning/opportunities/"+opportunity+"/apply",statement="{\"statement\":\"I want to learn.\"}";
        mvc.perform(post(apply).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(statement)).andExpect(status().isNotFound());
        mvc.perform(post(paths+"/"+opportunity+"/open").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"open\":true}")).andExpect(status().isOk());
        var application=mvc.perform(post(apply).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(statement)).andExpect(status().isCreated()).andReturn();
        String appId=json.readTree(application.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post(apply).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(statement)).andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(appId));
        mvc.perform(get("/api/nano/learning/applications").session(other.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        String review="/api/admin/learning/applications/"+appId+"/review";
        mvc.perform(post(review).session(student.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"UNDER_REVIEW\"}")).andExpect(status().isForbidden());
        mvc.perform(post(review).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"UNDER_REVIEW\"}")).andExpect(status().isOk());
        mvc.perform(post(review).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTED\",\"feedback\":\"We will contact you.\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/nano/learning/applications").session(student.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].status").value("ACCEPTED"));
    }
}
