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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AccountAuthenticationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired AccountService accountService;
    @Autowired PasswordEncoder encoder;

    private static final String PASSWORD = "integration-only-password";
    private String email() { return UUID.randomUUID() + "@example.test"; }
    private String registration(String email, String role) throws Exception {
        return json.writeValueAsString(Map.of("name", "Test Account", "email", email,
            "password", PASSWORD, "role", role, "company", "Example Company", "stream", "Java"));
    }

    @Test
    void registrationPersistsHashAndDoesNotExposeIt() throws Exception {
        String email = email();
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(registration(email.toUpperCase(java.util.Locale.ROOT), "nano")))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("nano"))
            .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.passwordHash").doesNotExist());
        var account = accounts.findByEmail(email).orElseThrow();
        assertThat(account.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(encoder.matches(PASSWORD, account.getPasswordHash())).isTrue();
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(registration(email, "nano"))).andExpect(status().isConflict());
    }

    @Test
    void rejectsAdminSelfRegistrationAndMissingCsrf() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registration(email(), "nano"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(registration(email(), "admin"))).andExpect(status().isBadRequest());
    }

    @Test
    void loginAuthenticatesAndSessionAuthorizesProfileButNotAdmin() throws Exception {
        String email = email();
        accountService.create("Client", email, PASSWORD, Role.PRO, "Example Company", null);
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "password", "incorrect"))))
            .andExpect(status().isUnauthorized());

        var handshake = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        var token = json.readTree(handshake.getResponse().getContentAsString());
        var session = (MockHttpSession) handshake.getRequest().getSession(false);
        assertThat(session).isNotNull();
        String initialId = session.getId();
        var login = mvc.perform(post("/api/auth/login").session(session)
                .header(token.get("headerName").asText(), token.get("token").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("pro")).andReturn();
        session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session.getId()).isNotEqualTo(initialId);
        mvc.perform(get("/api/auth/me").session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        mvc.perform(get("/api/admin/accounts").session(session)).andExpect(status().isForbidden());

        var newToken = json.readTree(mvc.perform(get("/api/auth/csrf").session(session))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/auth/logout").session(session)
                .header(newToken.get("headerName").asText(), newToken.get("token").asText()))
            .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void administratorCanListAccountsWithoutPasswordHashes() throws Exception {
        String email = email();
        accountService.create("Admin", email, PASSWORD, Role.ADMIN, null, null);
        var login = mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("admin")).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(get("/api/admin/accounts").session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray())
            .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist());
    }
}
