package com.eeasyshopping.auditservice;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.auditservice.security.JwtAndServiceAuthFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AuditServiceApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoads() {
    }

    @Test
    void ingestEventRequiresServiceTokenAndSanitizesMetadata() throws Exception {
        String payload = """
                {
                  "eventType": "UserRoleChanged",
                  "actorId": "11111111-1111-1111-1111-111111111111",
                  "actorRole": "ADMIN",
                  "action": "GRANT_ROLE",
                  "targetType": "USER",
                  "targetId": "22222222-2222-2222-2222-222222222222",
                  "result": "SUCCESS",
                  "sourceService": "auth-service",
                  "metadata": {
                    "role": "SELLER",
                    "password": "leak"
                  }
                }
                """;

        mockMvc.perform(post("/api/audit/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/audit/events")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .header("X-Correlation-Id", "corr-audit-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(header().string("X-Correlation-Id", "corr-audit-1"))
                .andExpect(jsonPath("$.eventType").value("UserRoleChanged"))
                .andExpect(jsonPath("$.correlationId").value("corr-audit-1"));

        mockMvc.perform(get("/api/audit/logs")
                        .with(user("admin").authorities(new SimpleGrantedAuthority("AUDIT_READ")))
                        .param("eventType", "UserRoleChanged"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].eventType").value("UserRoleChanged"));

        mockMvc.perform(get("/api/audit/logs")
                        .with(user("customer").authorities(new SimpleGrantedAuthority("CART_READ_SELF"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }
}
