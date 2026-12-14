package com.dailyfinance.api.market;

import com.dailyfinance.api.config.AwsProperties;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.util.Collection;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

@Component
public class PriceRefreshPublisher {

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
        SortedMap<String, AssetType> symbols = new TreeMap<>();
        assets.stream()
            .filter(asset -> asset.getType() != AssetType.CASH)
            .forEach(asset -> symbols.putIfAbsent(asset.getType().marketSymbol(asset.getSymbol()), asset.getType()));
        return symbols;
    }

    public List<String> publish(SortedMap<String, AssetType> symbols) {
        if (symbols.isEmpty()) {
            return List.of();
        }
        List<SymbolRequest> body = symbols.entrySet().stream()
            .map(entry -> new SymbolRequest(entry.getKey(), entry.getValue()))
            .toList();
        sqs.sendMessage(SendMessageRequest.builder()
            .queueUrl(queueUrl())
            .messageBody(toJson(new PriceRequest(body)))
            .build());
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
