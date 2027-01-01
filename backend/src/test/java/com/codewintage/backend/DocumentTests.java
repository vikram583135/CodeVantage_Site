package com.codewintage.backend;

import com.codewintage.backend.account.*;
import com.codewintage.backend.project.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class DocumentTests {
    @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired AccountService accounts;
    @Autowired ProjectRequestService requests; @Autowired ActiveProjectService projects;
    record TestAccount(String email,MockHttpSession session){}
    TestAccount account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="document-test-password";
        accounts.create("Document Test",email,password,role,role==Role.PRO?"Test Company":null,null);
        var r=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
        return new TestAccount(email,(MockHttpSession)r.getRequest().getSession(false));
    }
    MockMultipartFile pdf(String name,String message){return new MockMultipartFile("file",name,"application/pdf",("%PDF-1.7\n"+message).getBytes(StandardCharsets.UTF_8));}
    @Test void privateFilesRevisionAndAcknowledgement()throws Exception{
        var client=account(Role.PRO);var other=account(Role.PRO);var admin=account(Role.ADMIN);
        var request=requests.submit(client.email(),"Document project","Test documents",null,null);
        requests.review(request.id(),RequestStatus.UNDER_REVIEW,null);requests.review(request.id(),RequestStatus.ACCEPTED,null);
        var project=projects.start(request.id());
        String path="/api/admin/projects/"+project.id()+"/documents";
        mvc.perform(multipart(path).file(new MockMultipartFile("file","bad.pdf","application/pdf","not pdf".getBytes()))
            .param("title","Bad").param("kind","CONTRACT").session(admin.session()).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart(path).file(pdf("contract.pdf","v1")).param("title","Contract").param("kind","CONTRACT")
            .session(client.session()).with(csrf())).andExpect(status().isForbidden());
        var created=mvc.perform(multipart(path).file(pdf("contract.pdf","v1")).param("title","Contract").param("kind","CONTRACT")
            .session(admin.session()).with(csrf())).andExpect(status().isCreated()).andExpect(jsonPath("$.revision").value(1)).andReturn();
        String version=json.readTree(created.getResponse().getContentAsString()).get("id").asText();
        var list=mvc.perform(get("/api/pro/documents").session(client.session())).andExpect(status().isOk()).andReturn();
        String series=json.readTree(list.getResponse().getContentAsString()).get("content").get(0).get("document").get("id").asText();
        mvc.perform(get("/api/pro/documents").session(other.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/pro/documents/"+version+"/download").session(other.session())).andExpect(status().isNotFound());
        mvc.perform(get("/api/pro/documents/"+version+"/download").session(client.session())).andExpect(status().isOk())
            .andExpect(header().string("Content-Type","application/octet-stream")).andExpect(content().bytes(pdf("contract.pdf","v1").getBytes()));
        var revised=mvc.perform(multipart("/api/admin/documents/"+series+"/revisions").file(pdf("contract-v2.pdf","v2"))
            .session(admin.session()).with(csrf())).andExpect(status().isCreated()).andExpect(jsonPath("$.revision").value(2)).andReturn();
        String latest=json.readTree(revised.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post("/api/pro/documents/"+version+"/acknowledge").session(client.session()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isConflict());
        mvc.perform(post("/api/pro/documents/"+latest+"/acknowledge").session(other.session()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/pro/documents/"+latest+"/acknowledge").session(client.session()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"feedback\":\"Received\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.feedback").value("Received")).andExpect(jsonPath("$.acknowledgedAt").exists());
        mvc.perform(get("/api/admin/documents").session(admin.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
    }
}
