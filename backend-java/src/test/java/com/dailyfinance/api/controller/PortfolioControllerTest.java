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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.dailyfinance.api.market.QuoteRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.dailyfinance.api.market.Quote;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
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

    @MockitoBean
    private QuoteRepository quoteRepository;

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
    void addingASymbolYouAlreadyHoldIsConflict() throws Exception {
        mockMvc.perform(post("/api/v1/assets").with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"symbol":"aapl","name":"Apple","type":"STOCK","quantity":1,"purchasePrice":180}
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("You already hold AAPL as STOCK. Edit that holding instead."));
    }

    @Test
    void renamingAHoldingToOneYouAlreadyHoldIsConflict() throws Exception {
        Asset vti = assetRepository.save(new Asset("VTI", "Vanguard", AssetType.ETF, BigDecimal.ONE,
            BigDecimal.TEN, null, alice.getId()));

        mockMvc.perform(put("/api/v1/assets/" + vti.getId()).with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"symbol":"AAPL","name":"Apple","type":"STOCK","quantity":1,"purchasePrice":180}
                    """))
            .andExpect(status().isConflict());
        mockMvc.perform(put("/api/v1/assets/" + vti.getId()).with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content(VTI))
            .andExpect(status().isOk());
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
            .andExpect(jsonPath("$.errors.type").value("must be one of STOCK, CRYPTO, CASH, ETF, BOND"));
    }

    @Test
    void textQuantityIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/assets").with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content(VTI.replace("\"quantity\":2", "\"quantity\":\"two\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.quantity").value("must be a number"));
    }

    @Test
    void malformedJsonIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/assets").with(asAlice()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"symbol\":"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Request body is not valid JSON"));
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

    @Test
    void summaryUsesStoredMarketQuote() throws Exception {
        when(quoteRepository.findBySymbols(Set.of("AAPL"))).thenReturn(Map.of("AAPL", new Quote("AAPL", AssetType.STOCK,
            new BigDecimal("200"), new BigDecimal("190"), BigDecimal.TEN, new BigDecimal("5.26"), 100L,
            Instant.parse("2026-12-14T15:00:00Z"))));
        when(quoteRepository.findCloses(any(), any())).thenReturn(new TreeMap<>());

        mockMvc.perform(get("/api/v1/portfolio/summary").with(asAlice()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.assets[0].priceSource").value("MARKET"))
            .andExpect(jsonPath("$.assets[0].priceUpdatedAt").value("2026-12-14T15:00:00Z"))
            .andExpect(jsonPath("$.totalNetWorth").value(2000.00))
            .andExpect(jsonPath("$.marketDataAvailable").value(true));
    }
}
