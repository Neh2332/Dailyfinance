package com.dailyfinance.api.market;

import com.dailyfinance.api.config.AwsProperties;
import com.dailyfinance.api.model.AssetType;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;

@Repository
public class DynamoQuoteRepository implements QuoteRepository {

    private static final int BATCH_GET_LIMIT = 100;
    private static final int MAX_BATCH_ATTEMPTS = 5;
    private static final long BASE_BACKOFF_MILLIS = 25;

    private final DynamoDbClient dynamoDb;
    private final String pricesTable;
    private final String historyTable;

    public DynamoQuoteRepository(DynamoDbClient dynamoDb, AwsProperties properties) {
        this.dynamoDb = dynamoDb;
        this.pricesTable = properties.pricesTable();
        this.historyTable = properties.historyTable();
    }

    @Override
    public Map<String, Quote> findBySymbols(Collection<String> symbols) {
        List<String> unique = symbols.stream().distinct().toList();
        Map<String, Quote> quotes = new HashMap<>();
        for (int start = 0; start < unique.size(); start += BATCH_GET_LIMIT) {
            List<Map<String, AttributeValue>> keys = unique.subList(start, Math.min(start + BATCH_GET_LIMIT, unique.size()))
                .stream()
                .map(symbol -> Map.of("symbol", AttributeValue.fromS(symbol)))
                .toList();
            Map<String, KeysAndAttributes> pending = Map.of(pricesTable, KeysAndAttributes.builder().keys(keys).build());
            for (int attempt = 0; !pending.isEmpty(); attempt++) {
                if (attempt == MAX_BATCH_ATTEMPTS) {
                    throw SdkClientException.create("DynamoDB left price keys unprocessed after "
                        + MAX_BATCH_ATTEMPTS + " attempts");
                }
                if (attempt > 0) {
                    backOff(attempt);
                }
                BatchGetItemResponse response = dynamoDb.batchGetItem(BatchGetItemRequest.builder().requestItems(pending).build());
                response.responses().getOrDefault(pricesTable, List.of()).stream()
                    .map(DynamoQuoteRepository::toQuote)
                    .forEach(quote -> quotes.put(quote.symbol(), quote));
                pending = response.unprocessedKeys();
            }
        }
        return quotes;
    }

    private static void backOff(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(BASE_BACKOFF_MILLIS << attempt));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw SdkClientException.create("Interrupted while waiting to retry a price lookup", e);
        }
    }

    @Override
    public NavigableMap<LocalDate, BigDecimal> findCloses(String symbol, LocalDate from) {
        QueryRequest request = QueryRequest.builder()
            .tableName(historyTable)
            .keyConditionExpression("symbol = :symbol AND #date >= :from")
            .expressionAttributeNames(Map.of("#date", "date"))
            .expressionAttributeValues(Map.of(
                ":symbol", AttributeValue.fromS(symbol),
                ":from", AttributeValue.fromS(from.toString())))
            .build();
        NavigableMap<LocalDate, BigDecimal> closes = new TreeMap<>();
        dynamoDb.queryPaginator(request).items()
            .forEach(item -> closes.put(LocalDate.parse(item.get("date").s()), new BigDecimal(item.get("close").n())));
        return closes;
    }

    private static Quote toQuote(Map<String, AttributeValue> item) {
        return new Quote(
            item.get("symbol").s(),
            AssetType.valueOf(item.get("type").s()),
            number(item, "price"),
            number(item, "previousClose"),
            number(item, "change"),
            number(item, "changePercent"),
            item.containsKey("volume") ? Long.parseLong(item.get("volume").n()) : 0L,
            OffsetDateTime.parse(item.get("updatedAt").s()).toInstant()
        );
    }

    private static BigDecimal number(Map<String, AttributeValue> item, String name) {
        AttributeValue value = item.get(name);
        return value == null ? null : new BigDecimal(value.n());
    }
}
