package com.dailyfinance.api.market;

import com.dailyfinance.api.config.AwsProperties;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

@Component
public class PriceRefreshPublisher {

    static final int SYMBOLS_PER_MESSAGE = 20;

    private static final Logger log = LoggerFactory.getLogger(PriceRefreshPublisher.class);

    private final SqsClient sqs;
    private final ObjectMapper objectMapper;
    private final String queueName;
    private volatile String queueUrl;

    public PriceRefreshPublisher(SqsClient sqs, ObjectMapper objectMapper, AwsProperties properties) {
        this.sqs = sqs;
        this.objectMapper = objectMapper;
        this.queueName = properties.priceRequestsQueue();
    }

    public static SortedMap<String, AssetType> marketSymbols(Collection<Asset> assets) {
        return marketSymbolsOf(assets.stream().map(asset -> new MarketHolding(asset.getSymbol(), asset.getType())).toList());
    }

    public static SortedMap<String, AssetType> marketSymbolsOf(Collection<MarketHolding> holdings) {
        SortedMap<String, AssetType> symbols = new TreeMap<>();
        holdings.stream()
            .filter(holding -> holding.type() != AssetType.CASH)
            .forEach(holding -> symbols.putIfAbsent(holding.type().marketSymbol(holding.symbol()), holding.type()));
        return symbols;
    }

    public List<String> publish(SortedMap<String, AssetType> symbols) {
        if (symbols.isEmpty()) {
            return List.of();
        }
        List<SymbolRequest> requests = symbols.entrySet().stream()
            .map(entry -> new SymbolRequest(entry.getKey(), entry.getValue()))
            .toList();
        String requestId = Optional.ofNullable(MDC.get("requestId")).orElseGet(() -> UUID.randomUUID().toString());
        for (int start = 0; start < requests.size(); start += SYMBOLS_PER_MESSAGE) {
            List<SymbolRequest> chunk = requests.subList(start, Math.min(start + SYMBOLS_PER_MESSAGE, requests.size()));
            sqs.sendMessage(SendMessageRequest.builder()
                .queueUrl(queueUrl())
                .messageBody(toJson(new PriceRequest(chunk)))
                .messageAttributes(Map.of("requestId",
                    MessageAttributeValue.builder().dataType("String").stringValue(requestId).build()))
                .build());
        }
        log.info("Queued {} symbols in {} messages for request {}", requests.size(),
            (requests.size() + SYMBOLS_PER_MESSAGE - 1) / SYMBOLS_PER_MESSAGE, requestId);
        return List.copyOf(symbols.keySet());
    }

    private String queueUrl() {
        if (queueUrl == null) {
            queueUrl = sqs.getQueueUrl(GetQueueUrlRequest.builder().queueName(queueName).build()).queueUrl();
        }
        return queueUrl;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    record SymbolRequest(String symbol, AssetType type) {
    }

    record PriceRequest(List<SymbolRequest> symbols) {
    }
}
