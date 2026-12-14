package com.dailyfinance.api.market;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.config.AwsProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PriceRefreshPublisherTest {

    private static Asset asset(String symbol, AssetType type, long userId) {
        return new Asset(symbol, symbol, type, BigDecimal.ONE, BigDecimal.TEN, null, userId);
    }

    @Test
    void sameTickerWithDifferentTypesGetsSeparateMarketSymbols() {
        var symbols = PriceRefreshPublisher.marketSymbols(List.of(
            asset("ETH", AssetType.CRYPTO, 1L),
            asset("ETH", AssetType.STOCK, 2L),
            asset("VTI", AssetType.ETF, 1L),
            asset("SAVINGS", AssetType.CASH, 1L)));

        assertThat(symbols).containsExactly(
            Map.entry("ETH", AssetType.STOCK),
            Map.entry("ETH-USD", AssetType.CRYPTO),
            Map.entry("VTI", AssetType.ETF));
    }

    @Test
    void largeRefreshesAreSplitIntoMessagesThatShareARequestId() throws Exception {
        SqsClient sqs = mock(SqsClient.class);
        when(sqs.getQueueUrl(any(GetQueueUrlRequest.class))).thenReturn(GetQueueUrlResponse.builder().queueUrl("q").build());
        PriceRefreshPublisher publisher = new PriceRefreshPublisher(sqs, new ObjectMapper(),
            new AwsProperties(null, "us-east-1", "prices", "history", "queue"));
        SortedMap<String, AssetType> symbols = new TreeMap<>();
        IntStream.range(0, 45).forEach(i -> symbols.put("S" + i, AssetType.STOCK));

        MDC.put("requestId", "req-123");
        try {
            assertThat(publisher.publish(symbols)).hasSize(45);
        } finally {
            MDC.remove("requestId");
        }

        ArgumentCaptor<SendMessageRequest> sent = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqs, times(3)).sendMessage(sent.capture());
        ObjectMapper json = new ObjectMapper();
        assertThat(sent.getAllValues()).extracting(request -> {
            try {
                return json.readTree(request.messageBody()).get("symbols").size();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).containsExactly(20, 20, 5);
        assertThat(sent.getAllValues()).allSatisfy(request ->
            assertThat(request.messageAttributes().get("requestId").stringValue()).isEqualTo("req-123"));
    }
}
