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

@SpringBootTest(properties={"app.judge.enabled=false","app.judge.isolation-verified=false"})
@AutoConfigureMockMvc
class JudgeDisabledTests {
    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired ObjectMapper json;

    @Test void judgeIsDisabledAndOtherStudentAccessStillWorks()throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="Coding-disabled-password";
        accounts.create("Judge Disabled",email,password,Role.NANO,null,null);
        var login=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password))))
            .andExpect(status().isOk()).andReturn();
        var session=(MockHttpSession)login.getRequest().getSession(false);
        mvc.perform(get("/api/nano/coding/config").session(session)).andExpect(status().isOk())
            .andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(post("/api/nano/coding/submissions").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("versionId",UUID.randomUUID(),"requestId",UUID.randomUUID(),
                "source","public class Main {}", "language","JAVA")))).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/judge/health")).andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/judge/claim").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/nano/learning/activity").session(session)).andExpect(status().isOk());
    }
}
