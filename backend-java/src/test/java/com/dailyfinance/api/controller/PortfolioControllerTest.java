package com.dailyfinance.api.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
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

    @Autowired
    private MockMvc mockMvc;

    @Test
    void summaryReturnsSeededPortfolio() throws Exception {
        mockMvc.perform(get("/api/v1/portfolio/summary"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.assets", hasSize(9)))
            .andExpect(jsonPath("$.history", hasSize(30)))
            .andExpect(jsonPath("$.allocationByType.STOCK").isNumber());
    }

    @Test
    void createAssetReturnsCreated() throws Exception {
        String body = """
            {"symbol":"VTI","name":"Vanguard Total Market","type":"ETF","quantity":2,"purchasePrice":200,"currentPrice":250}
            """;

        mockMvc.perform(post("/api/v1/assets").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.totalValue").value(500.0));
    }

    @Test
    void createAssetWithMissingFieldsIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/assets").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"No symbol\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Request validation failed"))
            .andExpect(jsonPath("$.errors.symbol").exists())
            .andExpect(jsonPath("$.errors.quantity").exists());
    }

    @Test
    void updateAssetWithUnknownTypeIsBadRequest() throws Exception {
        String body = """
            {"symbol":"AAPL","name":"Apple Inc.","type":"NFT","quantity":1,"purchasePrice":1}
            """;

        mockMvc.perform(put("/api/v1/assets/1").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void missingAssetIsNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/assets/9999"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Asset not found with ID: 9999"));
    }

    @Test
    void marketPricesAreServed() throws Exception {
        mockMvc.perform(get("/api/v1/market/prices"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(7)))
            .andExpect(jsonPath("$[0].symbol").value("AAPL"));
    }
}
