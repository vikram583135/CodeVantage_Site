package com.codewintage.backend;
import com.codewintage.backend.auth.AuthenticationThrottle;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties={"app.auth.require-verified-email=true","app.mail.enabled=true","app.mail.from=test@example.test","app.public-url=https://example.test"})
@AutoConfigureMockMvc
class AccountLifecycleTests {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AuthenticationThrottle throttle;
    @MockitoBean JavaMailSender mail;
    String token(){
        var captor=ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(captor.capture());
        String text=captor.getValue().getText();
        return text.substring(text.indexOf("&token=")+7).split("\\s")[0];
    }

    @Test void verificationAndResetInvalidateOldSessions()throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="initial-secure-password",replacement="replacement-secure-password";
        String register=json.writeValueAsString(Map.of("name","Verification Test","email",email,"password",password,"role","nano"));
        String login=json.writeValueAsString(Map.of("email",email,"password",password));
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(register))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.emailVerified").value(false));
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(login)).andExpect(status().isUnauthorized());
        String verification=token();
        mvc.perform(post("/api/auth/verify-email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token",verification)))).andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/verify-email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token",verification)))).andExpect(status().isBadRequest());
        var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(login))
            .andExpect(status().isOk()).andReturn();
        var oldSession=(MockHttpSession)result.getRequest().getSession(false);
        clearInvocations(mail);
        mvc.perform(post("/api/auth/forgot-password").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email)))).andExpect(status().isAccepted());
        String reset=token();
        mvc.perform(post("/api/auth/reset-password").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token",reset,"password",replacement)))).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").session(oldSession)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(login)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",replacement)))).andExpect(status().isOk());
    }
    @Test void databaseRateLimitRejectsExcessAttempts(){
        String key=UUID.randomUUID().toString();
        throttle.check("test",key,2,3600);
        throttle.check("test",key,2,3600);
        assertThatThrownBy(()->throttle.check("test",key,2,3600)).isInstanceOf(ResponseStatusException.class);
    }
}
