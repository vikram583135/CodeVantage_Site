package com.codewintage.backend;

import com.codewintage.backend.account.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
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

@SpringBootTest
@AutoConfigureMockMvc
class ProjectRequestTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountService accounts;
    private static final String PASSWORD = "project-integration-password";

    MockHttpSession account(Role role) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        accounts.create("Project Test", email, PASSWORD, role, role == Role.PRO ? "Test Business" : null, null);
        var result = mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
            .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    String submit(MockHttpSession session, String title) throws Exception {
        var result = mvc.perform(post("/api/pro/project-requests").session(session).with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("title", title, "description", "Build a software portal", "budgetInr", 50000))))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SUBMITTED")).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void clientsOnlySeeTheirOwnRequestsAndCannotReview() throws Exception {
        var first = account(Role.PRO);
        var second = account(Role.PRO);
        String id = submit(first, "Owned project");
        mvc.perform(get("/api/pro/project-requests").session(first))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id));
        mvc.perform(get("/api/pro/project-requests").session(second))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/pro/project-requests/" + id).session(second)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/project-requests").session(first)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/project-requests/" + id + "/review").session(first).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"UNDER_REVIEW\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void adminReviewsAndClientReceivesStatusAndNotes() throws Exception {
        var client = account(Role.PRO);
        var admin = account(Role.ADMIN);
        String id = submit(client, "Review project");
        mvc.perform(get("/api/admin/project-requests").session(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isArray());
        String url = "/api/admin/project-requests/" + id + "/review";
        mvc.perform(post(url).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"ACCEPTED\"}")).andExpect(status().isConflict());
        mvc.perform(post(url).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"UNDER_REVIEW\"}")).andExpect(status().isOk());
        mvc.perform(post(url).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"DECLINED\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(url).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"ACCEPTED\",\"reviewNotes\":\"Schedule a discovery call\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));
        mvc.perform(get("/api/pro/project-requests/" + id).session(client)).andExpect(status().isOk())
            .andExpect(jsonPath("$.reviewNotes").value("Schedule a discovery call"));
    }

    @Test
    void guestsAndNanoAccountsCannotUseProApi() throws Exception {
        var nano = account(Role.NANO);
        mvc.perform(get("/api/pro/project-requests")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/pro/project-requests").session(nano)).andExpect(status().isForbidden());
    }
}
