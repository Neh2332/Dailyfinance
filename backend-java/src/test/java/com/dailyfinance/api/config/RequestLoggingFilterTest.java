package com.dailyfinance.api.config;

import com.dailyfinance.api.market.QuoteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RequestLoggingFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuoteRepository quoteRepository;

    @Test
    void generatesARequestIdWhenNoneIsSent() throws Exception {
        mockMvc.perform(get("/api/v1/assets"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    void echoesASafeRequestId() throws Exception {
        mockMvc.perform(get("/api/v1/assets").header("X-Request-Id", "trace-123"))
            .andExpect(header().string("X-Request-Id", "trace-123"));
    }

    @Test
    void replacesAnUnsafeRequestId() throws Exception {
        mockMvc.perform(get("/api/v1/assets").header("X-Request-Id", "bad\nid"))
            .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }
}
