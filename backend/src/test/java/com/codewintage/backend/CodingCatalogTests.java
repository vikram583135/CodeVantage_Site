package com.codewintage.backend;

import com.codewintage.backend.account.*;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class CodingCatalogTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountService accounts;

    MockHttpSession account(Role role)throws Exception{
        String email=UUID.randomUUID()+"@example.test",password="coding-catalog-test-password";
        accounts.create("Code test",email,password,role,role==Role.PRO?"Test company":null,null);
        var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password))))
            .andExpect(status().isOk()).andReturn();
        return (MockHttpSession)result.getRequest().getSession(false);
    }
    String body(String title)throws Exception{
        return json.writeValueAsString(Map.of(
            "title",title,"statement","Given two integers compute their sum.","topic","Arrays","difficulty","EASY",
            "inputFormat","Two integers","outputFormat","Integer sum","constraintsText","Both values fit in a signed integer.",
            "timeLimitMs",1000,"memoryLimitMb",256,
            "languages",List.of(Map.of("language","JAVA","starterCode","public class Main {}"),
                                 Map.of("language","PYTHON","starterCode","# starter"))));
    }
    String id(MvcResult result)throws Exception{return json.readTree(result.getResponse().getContentAsString()).get("problem").get("id").asText();}
    @Test void publishingFiltersImmutableVersionsAndPrivateDrafts()throws Exception{
        var admin=account(Role.ADMIN);var student=account(Role.NANO);var other=account(Role.NANO);var pro=account(Role.PRO);
        String a="/api/admin/coding/problems",s="/api/nano/coding/problems";
        String title="Addition "+UUID.randomUUID();
        var draft=mvc.perform(post(a).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(title)))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.problem.status").value("DRAFT")).andReturn();
        String id=id(draft),ap=a+"/"+id,sp=s+"/"+id;
        mvc.perform(get(sp).session(student)).andExpect(status().isNotFound());
        mvc.perform(get(a).session(student)).andExpect(status().isForbidden());
        mvc.perform(get(s).session(pro)).andExpect(status().isForbidden());
        mvc.perform(get(s).param("search",title).session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post(ap+"/publish").session(admin).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(post(ap+"/tests").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("sample",true,"inputText","1 2","expectedOutput","3")))).andExpect(status().isCreated());
        mvc.perform(post(ap+"/tests").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("sample",false,"inputText","hidden-input-832","expectedOutput","hidden-answer-832")))).andExpect(status().isCreated());
        mvc.perform(post(ap+"/publish").session(admin).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.problem.status").value("PUBLISHED"));
        mvc.perform(get(sp).session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.samples.length()").value(1))
            .andExpect(jsonPath("$.samples[0].expectedOutput").value("3")).andExpect(jsonPath("$.tests").doesNotExist())
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("hidden-input-832"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("hidden-answer-832"))));
        mvc.perform(get(s).param("search",title).param("topic","Arrays").param("difficulty","EASY").param("solved","false").session(student))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(id));
        mvc.perform(get(s).param("search",title).param("difficulty","HARD").session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        String java=sp+"/drafts/JAVA",python=sp+"/drafts/PYTHON";
        mvc.perform(get(java).session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.sourceCode").value("public class Main {}"));
        mvc.perform(post(java).session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("sourceCode","private edited code")))).andExpect(status().isOk());
        mvc.perform(get(java).session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.sourceCode").value("private edited code"));
        mvc.perform(get(java).session(other)).andExpect(status().isOk()).andExpect(jsonPath("$.sourceCode").value("public class Main {}"));
        mvc.perform(get(python).session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.sourceCode").value("# starter"));
        mvc.perform(post(ap).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("Edited live"))).andExpect(status().isConflict());
        mvc.perform(post(ap+"/tests").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("sample",true,"inputText","a","expectedOutput","b")))).andExpect(status().isConflict());
        var revised=mvc.perform(post(ap+"/revisions").session(admin).with(csrf())).andExpect(status().isCreated())
            .andExpect(jsonPath("$.problem.version").value(2)).andExpect(jsonPath("$.tests.length()").value(2)).andReturn();
        String v2=id(revised);mvc.perform(get(s+"/"+v2).session(student)).andExpect(status().isNotFound());
        mvc.perform(post(a+"/"+v2+"/publish").session(admin).with(csrf())).andExpect(status().isOk());
        mvc.perform(get(sp).session(student)).andExpect(status().isNotFound());
        mvc.perform(get(a+"/"+id).session(admin)).andExpect(status().isOk()).andExpect(jsonPath("$.problem.status").value("ARCHIVED"));
        mvc.perform(get(s+"/"+v2+"/drafts/JAVA").session(student)).andExpect(status().isOk()).andExpect(jsonPath("$.sourceCode").value("public class Main {}"));
        mvc.perform(post(a+"/"+v2+"/archive").session(admin).with(csrf())).andExpect(status().isOk());
        mvc.perform(get(s+"/"+v2).session(student)).andExpect(status().isNotFound());
    }
}
