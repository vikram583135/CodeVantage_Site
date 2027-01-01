package com.codewintage.backend;

import com.codewintage.backend.account.*;
import com.codewintage.backend.project.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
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
class BillingTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountService accounts;
    @Autowired ProjectRequestService requests;
    @Autowired ActiveProjectService projects;
    private static final String PASSWORD="billing-integration-password";
    record TestAccount(String email, MockHttpSession session) {}

    TestAccount account(Role role) throws Exception {
        String email=UUID.randomUUID()+"@example.test";
        accounts.create("Billing Test",email,PASSWORD,role,role==Role.PRO?"Test Company":null,null);
        var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",PASSWORD))))
            .andExpect(status().isOk()).andReturn();
        return new TestAccount(email,(MockHttpSession)result.getRequest().getSession(false));
    }

    @Test
    void invoicesStayPrivateUntilIssuedAndPaymentsCannotExceedBalance() throws Exception {
        var client=account(Role.PRO);var other=account(Role.PRO);var admin=account(Role.ADMIN);
        var request=requests.submit(client.email(),"Billing project","Test invoice",null,null);
        requests.review(request.id(),RequestStatus.UNDER_REVIEW,null);
        requests.review(request.id(),RequestStatus.ACCEPTED,null);
        var project=projects.start(request.id());
        String create="/api/admin/projects/"+project.id()+"/invoices";
        String invoiceJson=json.writeValueAsString(Map.of("description","Initial design","amount",1000.50,"dueDate",LocalDate.now().plusDays(7).toString()));
        mvc.perform(post(create).session(client.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(invoiceJson))
            .andExpect(status().isForbidden());
        var result=mvc.perform(post(create).session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(invoiceJson))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT")).andReturn();
        String id=json.readTree(result.getResponse().getContentAsString()).get("id").asText();
        String path="/api/admin/invoices/"+id;
        String date=LocalDate.now().toString();
        String payment=json.writeValueAsString(Map.of("amount",400.25,"method","UPI","paymentDate",date,"reference","TEST-1"));
        mvc.perform(get("/api/pro/invoices/"+id).session(client.session())).andExpect(status().isNotFound());
        mvc.perform(post(path+"/payments").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(payment)).andExpect(status().isConflict());
        mvc.perform(post(path+"/issue").session(admin.session()).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ISSUED"));
        mvc.perform(get("/api/pro/invoices/"+id).session(other.session())).andExpect(status().isNotFound());
        mvc.perform(get("/api/pro/invoices").session(other.session())).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(post(path+"/payments").session(client.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(payment)).andExpect(status().isForbidden());
        mvc.perform(post(path+"/payments").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(payment))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PARTIAL")).andExpect(jsonPath("$.balance").value(600.25));
        mvc.perform(post(path+"/payments").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(payment)).andExpect(status().isConflict());
        String over=json.writeValueAsString(Map.of("amount",601,"method","CASH","paymentDate",date,"reference","TEST-OVER"));
        mvc.perform(post(path+"/payments").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(over)).andExpect(status().isBadRequest());
        String second=json.writeValueAsString(Map.of("amount",600.25,"method","BANK_TRANSFER","paymentDate",date,"reference","TEST-2"));
        mvc.perform(post(path+"/payments").session(admin.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(second))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID")).andExpect(jsonPath("$.balance").value(0));
        mvc.perform(get("/api/pro/invoices/"+id).session(client.session())).andExpect(status().isOk())
            .andExpect(jsonPath("$.payments.length()").value(2)).andExpect(jsonPath("$.paidAmount").value(1000.5));
    }
}
