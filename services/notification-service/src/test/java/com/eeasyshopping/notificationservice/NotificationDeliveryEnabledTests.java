package com.eeasyshopping.notificationservice;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.notificationservice.repository.NotificationDeliveryRepository;
import com.eeasyshopping.notificationservice.repository.NotificationRepository;
import com.eeasyshopping.notificationservice.security.JwtAndServiceAuthFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "app.mail.host=smtp.eeasyshopping.local",
        "app.fcm.enabled=true"
})
@AutoConfigureMockMvc
class NotificationDeliveryEnabledTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationDeliveryRepository deliveryRepository;

    @BeforeEach
    void cleanDatabase() {
        deliveryRepository.deleteAll();
        notificationRepository.deleteAll();
    }

    @Test
    void ingestEventMarksEmailAndFcmSentWhenConfigured() throws Exception {
        String payload = """
                {
                  "userId": "33333333-3333-3333-3333-333333333333",
                  "email": "customer@eeasyshopping.local",
                  "eventType": "PAYMENT_SUCCEEDED",
                  "title": "Thanh toán thành công",
                  "content": "Đơn hàng của bạn đã được thanh toán."
                }
                """;

        mockMvc.perform(post("/api/notifications/events")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.deliveries", hasSize(3)))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='IN_APP')].status").value("SENT"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].status").value("SENT"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].recipient").value("customer@eeasyshopping.local"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='FCM')].status").value("SENT"));
    }
}
