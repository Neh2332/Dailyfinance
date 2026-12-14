package com.dailyfinance.api.market;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.model.User;
import com.dailyfinance.api.repository.AssetRepository;
import com.dailyfinance.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class MarketControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @MockitoBean
    private QuoteRepository quoteRepository;

    @MockitoBean
    private SqsClient sqsClient;

    private User erin;

    @BeforeEach
    void setUp() {
        erin = userRepository.save(new User("erin", "unused-hash"));
    }

    private RequestPostProcessor asErin() {
        return jwt().jwt(token -> token.subject(erin.getId().toString()));
    }

    private void hold(String symbol, AssetType type) {
        assetRepository.save(new Asset(symbol, symbol, type, BigDecimal.ONE, BigDecimal.TEN, null, erin.getId()));
    }

    private static Quote quote(String symbol, AssetType type) {
        return new Quote(symbol, type, new BigDecimal("338.81"), new BigDecimal("338.65"), new BigDecimal("0.16"),
            new BigDecimal("0.05"), 6366225L, Instant.parse("2026-12-14T15:22:33Z"));
    }

    @Test
    void pricesComeFromTheQuoteStore() throws Exception {
        hold("AAPL", AssetType.STOCK);
        when(quoteRepository.findBySymbols(any())).thenReturn(Map.of("AAPL", quote("AAPL", AssetType.STOCK)));

        mockMvc.perform(get("/api/v1/market/prices").with(asErin()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].symbol").value("AAPL"))
            .andExpect(jsonPath("$[0].price").value(338.81))
            .andExpect(jsonPath("$[0].changePercent").value(0.05))
            .andExpect(jsonPath("$[0].updatedAt").value("2026-12-14T15:22:33Z"));
    }

    @Test
    void pricesCoverOnlyTheCallersHoldings() throws Exception {
        User frank = userRepository.save(new User("frank", "unused-hash"));
        assetRepository.save(new Asset("TSLA", "Tesla", AssetType.STOCK, BigDecimal.ONE, BigDecimal.TEN, null, frank.getId()));
        hold("AAPL", AssetType.STOCK);
        hold("SAVINGS", AssetType.CASH);
        when(quoteRepository.findBySymbols(any())).thenReturn(Map.of("AAPL", quote("AAPL", AssetType.STOCK)));

        mockMvc.perform(get("/api/v1/market/prices").with(asErin()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].symbol").value("AAPL"));

        verify(quoteRepository).findBySymbols(Set.of("AAPL"));
    }

    @Test
    void pricesWithoutMarketHoldingsAreEmpty() throws Exception {
        hold("SAVINGS", AssetType.CASH);
        when(quoteRepository.findBySymbols(any())).thenReturn(Map.of());

        mockMvc.perform(get("/api/v1/market/prices").with(asErin()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unreachableQuoteStoreIsServiceUnavailable() throws Exception {
        hold("AAPL", AssetType.STOCK);
        when(quoteRepository.findBySymbols(any())).thenThrow(SdkClientException.create("connection refused"));

        mockMvc.perform(get("/api/v1/market/prices").with(asErin()))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.detail").value("Market data service is unavailable"));
    }

    @Test
    void refreshQueuesTheCallersMarketSymbols() throws Exception {
        hold("BTC", AssetType.CRYPTO);
        hold("AAPL", AssetType.STOCK);
        hold("SAVINGS", AssetType.CASH);
        when(sqsClient.getQueueUrl(any(GetQueueUrlRequest.class)))
            .thenReturn(GetQueueUrlResponse.builder().queueUrl("http://queue").build());

        mockMvc.perform(post("/api/v1/market/refresh").with(asErin()))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.symbols").value(org.hamcrest.Matchers.contains("AAPL", "BTC-USD")));

        ArgumentCaptor<SendMessageRequest> sent = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient).sendMessage(sent.capture());
        assertThat(sent.getValue().queueUrl()).isEqualTo("http://queue");
        assertThat(sent.getValue().messageBody())
            .isEqualTo("{\"symbols\":[{\"symbol\":\"AAPL\",\"type\":\"STOCK\"},{\"symbol\":\"BTC-USD\",\"type\":\"CRYPTO\"}]}");
    }

    @Test
    void refreshWithoutMarketHoldingsSendsNothing() throws Exception {
        hold("SAVINGS", AssetType.CASH);

        mockMvc.perform(post("/api/v1/market/refresh").with(asErin()))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.symbols").isEmpty());

        verify(sqsClient, never()).sendMessage(any(SendMessageRequest.class));
    }

    @Test
    void marketEndpointsNeedAToken() throws Exception {
        mockMvc.perform(get("/api/v1/market/prices")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/market/refresh")).andExpect(status().isUnauthorized());
    }
}
