package com.dailyfinance.api.market;

import com.dailyfinance.api.config.AwsProperties;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DynamoQuoteRepositoryRetryTest {

    private final DynamoDbClient dynamoDb = mock(DynamoDbClient.class);

    private DynamoQuoteRepository repository() {
        return new DynamoQuoteRepository(dynamoDb, new AwsProperties(null, "us-east-1", "prices", "history", "queue"));
    }

    private static Map<String, AttributeValue> item(String symbol) {
        return Map.of(
            "symbol", AttributeValue.fromS(symbol),
            "type", AttributeValue.fromS("STOCK"),
            "price", AttributeValue.fromN("10"),
            "updatedAt", AttributeValue.fromS("2026-12-14T15:22:33+00:00"));
    }

    private static Map<String, KeysAndAttributes> unprocessed(String symbol) {
        return Map.of("prices", KeysAndAttributes.builder()
            .keys(List.of(Map.of("symbol", AttributeValue.fromS(symbol)))).build());
    }

    @Test
    void retriesUnprocessedKeysUntilEveryQuoteIsRead() {
        DynamoQuoteRepository repository = repository();
        when(dynamoDb.batchGetItem(any(BatchGetItemRequest.class)))
            .thenReturn(BatchGetItemResponse.builder()
                .responses(Map.of("prices", List.of(item("AAPL"))))
                .unprocessedKeys(unprocessed("MSFT")).build())
            .thenReturn(BatchGetItemResponse.builder()
                .responses(Map.of("prices", List.of(item("MSFT")))).build());

        assertThat(repository.findBySymbols(List.of("AAPL", "MSFT"))).containsOnlyKeys("AAPL", "MSFT");
        verify(dynamoDb, times(2)).batchGetItem(any(BatchGetItemRequest.class));
    }

    @Test
    void failsInsteadOfReturningAPartialAnswer() {
        DynamoQuoteRepository repository = repository();
        when(dynamoDb.batchGetItem(any(BatchGetItemRequest.class)))
            .thenReturn(BatchGetItemResponse.builder().unprocessedKeys(unprocessed("MSFT")).build());

        assertThatThrownBy(() -> repository.findBySymbols(List.of("MSFT")))
            .isInstanceOf(SdkClientException.class)
            .hasMessageContaining("unprocessed after 5 attempts");
        verify(dynamoDb, times(5)).batchGetItem(any(BatchGetItemRequest.class));
    }
}
