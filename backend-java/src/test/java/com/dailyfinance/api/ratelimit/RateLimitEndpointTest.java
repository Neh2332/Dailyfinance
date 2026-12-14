package com.dailyfinance.api.ratelimit;

import com.dailyfinance.api.market.QuoteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "dailyfinance.rate-limit.login-requests=2")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RateLimitEndpointTest {

    private static final String UNKNOWN = """
        {"username":"nobody","password":"wrong-password"}
        """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuoteRepository quoteRepository;

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    @Test
    void tooManyLoginsFromOneAddressGet429() throws Exception {
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/auth/login").with(from("10.1.1.1"))
                    .contentType(MediaType.APPLICATION_JSON).content(UNKNOWN))
                .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login").with(from("10.1.1.1"))
                .contentType(MediaType.APPLICATION_JSON).content(UNKNOWN))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"))
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Too many requests")));

        mockMvc.perform(post("/api/v1/auth/login").with(from("10.1.1.2"))
                .contentType(MediaType.APPLICATION_JSON).content(UNKNOWN))
            .andExpect(status().isUnauthorized());
    }
}
