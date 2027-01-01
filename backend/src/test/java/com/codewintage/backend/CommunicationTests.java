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
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest @AutoConfigureMockMvc
class CommunicationTests {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AccountService accounts;
    @Autowired ProjectRequestService requests;@Autowired ActiveProjectService projects;
    record TestAccount(String email,MockHttpSession session){}
    TestAccount account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="messages-test-password";
        accounts.create("Message Test",email,password,role,role==Role.PRO?"Test Company":null,null);
        var r=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
        return new TestAccount(email,(MockHttpSession)r.getRequest().getSession(false));
    }
    @Test void privateConversationAndNotifications()throws Exception{
        var client=account(Role.PRO);var other=account(Role.PRO);var admin=account(Role.ADMIN);
        var request=requests.submit(client.email(),"Message project","Private chat",null,null);
        requests.review(request.id(),RequestStatus.UNDER_REVIEW,null);requests.review(request.id(),RequestStatus.ACCEPTED,null);
        var project=projects.start(request.id());
        String pro="/api/pro/projects/"+project.id()+"/messages",staff="/api/admin/projects/"+project.id()+"/messages";
        mvc.perform(post(pro).session(other.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"body\":\"Unauthorized\"}")).andExpect(status().isNotFound());
        mvc.perform(post(pro).session(client.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"body\":\"How is progress?\"}")).andExpect(status().isCreated()).andExpect(jsonPath("$.senderRole").value("pro"));
        mvc.perform(get(staff).session(admin.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].body").value("How is progress?"));
        mvc.perform(post(staff).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"body\":\"Design is ready.\"}")).andExpect(status().isCreated());
        mvc.perform(get(pro).session(client.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].body").value("Design is ready."));
        mvc.perform(get(pro).session(other.session())).andExpect(status().isNotFound());
        var inbox=mvc.perform(get("/api/pro/notifications").session(client.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.unreadCount").isNumber()).andReturn();
        var rows=json.readTree(inbox.getResponse().getContentAsString()).get("items").get("content");
        String notification=null;
        for(var row:rows)if(row.get("kind").asText().equals("MESSAGE"))notification=row.get("id").asText();
        assertThat(notification).isNotNull();
        mvc.perform(post("/api/pro/notifications/"+notification+"/read").session(other.session()).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/pro/notifications/"+notification+"/read").session(client.session()).with(csrf())).andExpect(status().isNoContent());
        var after=mvc.perform(get("/api/pro/notifications").session(client.session())).andExpect(status().isOk()).andReturn();
        var contents=json.readTree(after.getResponse().getContentAsString()).get("items").get("content");
        for(var row:contents)if(row.get("id").asText().equals(notification))assertThat(row.get("readAt").isNull()).isFalse();
        mvc.perform(get("/api/admin/notifications").session(admin.session())).andExpect(status().isOk()).andExpect(jsonPath("$.items.content").isArray());
    }
}
