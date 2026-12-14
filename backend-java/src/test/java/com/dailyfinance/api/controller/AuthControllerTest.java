package com.dailyfinance.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.dailyfinance.api.market.QuoteRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    private static final String CAROL = "{\"username\":\"carol\",\"password\":\"correct-horse\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuoteRepository quoteRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private String register(String body) throws Exception {
        String json = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(json);
        return node.get("token").asText();
    }

    @Test
    void registeredTokenOpensAnEmptyPortfolio() throws Exception {
        String token = register(CAROL);

        mockMvc.perform(get("/api/v1/portfolio/summary").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.assets.length()").value(0))
            .andExpect(jsonPath("$.totalProfitLossPercentage").isEmpty());
    }

    @Test
    void duplicateUsernameIsConflict() throws Exception {
        register(CAROL);

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(CAROL.replace("carol", "CAROL")))
            .andExpect(status().isConflict());
    }

    @Test
    void usernamesAreStoredInLowerCase() throws Exception {
        register(CAROL.replace("carol", "Carol"));

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(CAROL.replace("carol", "cAROL")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("carol"));
    }

    @Test
    void loginWithCorrectPasswordReturnsToken() throws Exception {
        register(CAROL);

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(CAROL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andExpect(jsonPath("$.username").value("carol"));
    }

    @Test
    void loginWithWrongPasswordIsUnauthorized() throws Exception {
        register(CAROL);

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(CAROL.replace("correct-horse", "wrong-password")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").value("Invalid username or password"));
    }

    @Test
    void loginForUnknownUserIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(CAROL))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shortPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"dave\",\"password\":\"short\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = register(CAROL);

        mockMvc.perform(get("/api/v1/portfolio/summary").header("Authorization", "Bearer " + token + "x"))
            .andExpect(status().isUnauthorized());
    }
}
