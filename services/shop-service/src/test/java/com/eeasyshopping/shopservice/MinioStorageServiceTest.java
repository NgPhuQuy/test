package com.eeasyshopping.shopservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.eeasyshopping.shopservice.service.MinioStorageService;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class MinioStorageServiceTest {

    @Test
    void uploadSignsRequestWithAwsSigV4AndReturnsPublicUrl() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();

        Constructor<MinioStorageService> ctor = MinioStorageService.class.getDeclaredConstructor(
                RestClient.class,
                String.class,
                String.class,
                String.class,
                String.class,
                String.class,
                String.class
        );
        ctor.setAccessible(true);
        MinioStorageService service = ctor.newInstance(
                restClient,
                "http://localhost:9000",
                "http://localhost:9000/eeasyshopping-media",
                "minioadmin",
                "change_me_minio",
                "eeasyshopping-media",
                "auto"
        );

        server.expect(requestTo("http://localhost:9000/eeasyshopping-media/media/u1/sample.png"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(header("Authorization", Matchers.startsWith("AWS4-HMAC-SHA256 Credential=minioadmin/")))
                .andExpect(header("x-amz-date", Matchers.notNullValue()))
                .andExpect(header("x-amz-content-sha256", Matchers.hasLength(64)))
                .andRespond(withSuccess());

        String url = service.upload("media/u1/sample.png", "hello".getBytes(StandardCharsets.UTF_8), "image/png");
        assertEquals("http://localhost:9000/eeasyshopping-media/media/u1/sample.png", url);
        server.verify();
    }
}
