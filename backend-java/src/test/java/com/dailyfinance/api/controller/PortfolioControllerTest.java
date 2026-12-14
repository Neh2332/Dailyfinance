package com.dailyfinance.api.controller;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.model.User;
import com.dailyfinance.api.repository.AssetRepository;
import com.dailyfinance.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class PortfolioControllerTest {

    private static final String VTI = """
        {"symbol":"vti","name":"Vanguard Total Market","type":"ETF","quantity":2,"purchasePrice":250}
        """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    private User alice;
    private Asset bobsAsset;

    @BeforeEach
    void setUp() {
        alice = userRepository.save(new User("alice", "unused-hash"));
        User bob = userRepository.save(new User("bob", "unused-hash"));
        assetRepository.save(new Asset("AAPL", "Apple", AssetType.STOCK, new BigDecimal("10"),
            new BigDecimal("100"), new BigDecimal("150"), alice.getId()));
        bobsAsset = assetRepository.save(new Asset("BTC", "Bitcoin", AssetType.CRYPTO, BigDecimal.ONE,
            new BigDecimal("20000"), null, bob.getId()));
    }

    private RequestPostProcessor asAlice() {
        return jwt().jwt(token -> token.subject(alice.getId().toString()));
    }

    @Test
    void requestsWithoutTokenAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/portfolio/summary"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void summaryOnlyIncludesTheCallersAssets() throws Exception {
        mockMvc.perform(get("/api/v1/portfolio/summary").with(asAlice()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.assets.length()").value(1))
            .andExpect(jsonPath("$.assets[0].symbol").value("AAPL"))
            .andExpect(jsonPath("$.totalNetWorth").value(1500.00))
            .andExpect(jsonPath("$.totalProfitLossPercentage").value(50.00));
    }

    @Test
    void createReturnsCreatedAsset() throws Exception {
        mockMvc.perform(post("/api/v1/assets").with(asAlice()).contentType(MediaType.APPLICATION_JSON).content(VTI))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.symbol").value("VTI"))
            .andExpect(jsonPath("$.totalValue").value(500.00));
    }

    @Test
    void createWithMissingFieldsIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/assets").with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"No symbol\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Request validation failed"))
            .andExpect(jsonPath("$.errors.symbol").exists())
            .andExpect(jsonPath("$.errors.quantity").exists());
    }

    @Test
    void unknownAssetTypeIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/assets").with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content(VTI.replace("ETF", "NFT")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void negativeQuantityIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/assets").with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content(VTI.replace("\"quantity\":2", "\"quantity\":-2")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.quantity").exists());
    }

    @Test
    void anotherUsersAssetIsNotFound() throws Exception {
        String path = "/api/v1/assets/" + bobsAsset.getId();
        mockMvc.perform(get(path).with(asAlice())).andExpect(status().isNotFound());
        mockMvc.perform(put(path).with(asAlice()).contentType(MediaType.APPLICATION_JSON).content(VTI))
            .andExpect(status().isNotFound());
        mockMvc.perform(delete(path).with(asAlice())).andExpect(status().isNotFound());
    }

    @Test
    void missingAssetIsNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/assets/9999").with(asAlice()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Asset not found with ID: 9999"));
    }
}
