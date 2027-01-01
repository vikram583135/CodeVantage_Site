package com.codewintage.backend;

import com.codewintage.backend.account.*;
import com.codewintage.backend.project.*;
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
class ActiveProjectTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountService accounts;
    @Autowired ProjectRequestService requests;
    private static final String PASSWORD = "integration-project-password";

    record TestAccount(String email, MockHttpSession session) {}

    TestAccount account(Role role) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        accounts.create("Milestone Test", email, PASSWORD, role, role == Role.PRO ? "Example Company" : null, null);
        var result = mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
            .andExpect(status().isOk()).andReturn();
        return new TestAccount(email, (MockHttpSession) result.getRequest().getSession(false));
    }

    @Test
    void projectsRequireAcceptedRequestsAndCannotBeDuplicated() throws Exception {
        var client = account(Role.PRO);
        var admin = account(Role.ADMIN);
        var request = requests.submit(client.email(), "Project lifecycle", "Design and build a portal", null, null);
        String path = "/api/admin/project-requests/" + request.id() + "/start-project";
        mvc.perform(post(path).session(admin.session()).with(csrf())).andExpect(status().isConflict());
        requests.review(request.id(), RequestStatus.UNDER_REVIEW, null);
        requests.review(request.id(), RequestStatus.ACCEPTED, null);
        mvc.perform(post(path).session(client.session()).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(path).session(admin.session()).with(csrf()))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.progress").value(0))
            .andExpect(jsonPath("$.requestId").value(request.id().toString()));
        mvc.perform(post(path).session(admin.session()).with(csrf())).andExpect(status().isConflict());
    }

    @Test
    void milestoneProgressIsCalculatedAndClientAccessIsIsolated() throws Exception {
        var client = account(Role.PRO);
        var other = account(Role.PRO);
        var admin = account(Role.ADMIN);
        var request = requests.submit(client.email(), "Milestones", "Deliver two stages", null, null);
        requests.review(request.id(), RequestStatus.UNDER_REVIEW, null);
        requests.review(request.id(), RequestStatus.ACCEPTED, null);
        var start = mvc.perform(post("/api/admin/project-requests/" + request.id() + "/start-project")
            .session(admin.session()).with(csrf())).andExpect(status().isCreated()).andReturn();
        String projectId = json.readTree(start.getResponse().getContentAsString()).get("id").asText();
        String adminPath = "/api/admin/projects/" + projectId + "/milestones";
        var first = mvc.perform(post(adminPath).session(admin.session()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Design\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("TODO")).andReturn();
        String milestoneId = json.readTree(first.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post(adminPath).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"Development\"}")).andExpect(status().isCreated());
        mvc.perform(post(adminPath).session(client.session()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Unauthorized\"}"))
            .andExpect(status().isForbidden());
        String update = adminPath + "/" + milestoneId + "/status";
        mvc.perform(post(update).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"COMPLETED\"}")).andExpect(status().isConflict());
        mvc.perform(post(update).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"IN_PROGRESS\"}")).andExpect(status().isOk());
        mvc.perform(post(update).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"COMPLETED\",\"updateNotes\":\"Design signed off\"}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/pro/projects/" + projectId).session(client.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.progress").value(50)).andExpect(jsonPath("$.completedMilestones").value(1))
            .andExpect(jsonPath("$.totalMilestones").value(2)).andExpect(jsonPath("$.milestones[0].updateNotes").value("Design signed off"));
        mvc.perform(get("/api/pro/projects/" + projectId).session(other.session())).andExpect(status().isNotFound());
        mvc.perform(get("/api/pro/projects").session(other.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/pro/projects").session(client.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(projectId));
        mvc.perform(get("/api/admin/projects").session(admin.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isArray());
    }
}
