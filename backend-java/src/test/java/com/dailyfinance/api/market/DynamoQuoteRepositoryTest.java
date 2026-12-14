package com.dailyfinance.api.market;

import com.dailyfinance.api.config.AwsProperties;
import com.dailyfinance.api.model.AssetType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class DynamoQuoteRepositoryTest {

    @Container
    private static final LocalStackContainer LOCALSTACK =
        new LocalStackContainer(DockerImageName.parse("localstack/localstack:4.14"))
            .withServices(LocalStackContainer.Service.DYNAMODB);

    private static DynamoDbClient dynamoDb;
    private static DynamoQuoteRepository repository;

    @BeforeAll
    static void createTables() {
        dynamoDb = DynamoDbClient.builder()
            .endpointOverride(LOCALSTACK.getEndpoint())
            .region(Region.of(LOCALSTACK.getRegion()))
            .credentialsProvider(StaticCredentialsProvider.create(
                AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
            .build();
        dynamoDb.createTable(table -> table.tableName("prices").billingMode(BillingMode.PAY_PER_REQUEST)
            .attributeDefinitions(attribute("symbol"))
            .keySchema(key("symbol", KeyType.HASH)));
        dynamoDb.createTable(table -> table.tableName("history").billingMode(BillingMode.PAY_PER_REQUEST)
            .attributeDefinitions(attribute("symbol"), attribute("date"))
            .keySchema(key("symbol", KeyType.HASH), key("date", KeyType.RANGE)));

        putQuote("AAPL", "STOCK", "338.8100", "0.05");
        putQuote("BTC", "CRYPTO", "47025.2812", null);
        for (String[] close : List.of(new String[]{"2026-12-01", "330.5"}, new String[]{"2026-12-02", "331.25"},
                new String[]{"2026-12-03", "335"})) {
            dynamoDb.putItem(item -> item.tableName("history").item(Map.of(
                "symbol", AttributeValue.fromS("AAPL"),
                "date", AttributeValue.fromS(close[0]),
                "close", AttributeValue.fromN(close[1]))));
        }
        repository = new DynamoQuoteRepository(dynamoDb, new AwsProperties(null, "us-east-1", "prices", "history", "queue"));
    }

    @AfterAll
    static void closeClient() {
        dynamoDb.close();
    }

    private static AttributeDefinition attribute(String name) {
        return AttributeDefinition.builder().attributeName(name).attributeType(ScalarAttributeType.S).build();
    }

    private static KeySchemaElement key(String name, KeyType type) {
        return KeySchemaElement.builder().attributeName(name).keyType(type).build();
    }

    private static void putQuote(String symbol, String type, String price, String changePercent) {
        Map<String, AttributeValue> item = new java.util.HashMap<>(Map.of(
            "symbol", AttributeValue.fromS(symbol),
            "type", AttributeValue.fromS(type),
            "price", AttributeValue.fromN(price),
            "previousClose", AttributeValue.fromN(price),
            "change", AttributeValue.fromN("0"),
            "volume", AttributeValue.fromN("1000"),
            "updatedAt", AttributeValue.fromS("2026-12-14T15:22:33+00:00")));
        if (changePercent != null) {
            item.put("changePercent", AttributeValue.fromN(changePercent));
        }
        dynamoDb.putItem(request -> request.tableName("prices").item(item));
    }

    @Test
    void findBySymbolsMapsEveryAttribute() {
        Map<String, Quote> quotes = repository.findBySymbols(List.of("AAPL", "BTC"));

        assertThat(quotes).containsOnlyKeys("AAPL", "BTC");
        Quote apple = quotes.get("AAPL");
        assertThat(apple.type()).isEqualTo(AssetType.STOCK);
        assertThat(apple.price()).isEqualByComparingTo("338.81");
        assertThat(apple.changePercent()).isEqualByComparingTo("0.05");
        assertThat(apple.volume()).isEqualTo(1000L);
        assertThat(apple.updatedAt()).isEqualTo(Instant.parse("2026-12-14T15:22:33Z"));
        assertThat(quotes.get("BTC").changePercent()).isNull();
    }

    @Test
    void findBySymbolsSkipsUnknownSymbols() {
        Map<String, Quote> quotes = repository.findBySymbols(List.of("BTC", "NOPE", "BTC"));

        assertThat(quotes).containsOnlyKeys("BTC");
        assertThat(quotes.get("BTC").type()).isEqualTo(AssetType.CRYPTO);
    }

    @Test
    void findClosesStartsAtTheGivenDate() {
        var closes = repository.findCloses("AAPL", LocalDate.of(2026, 12, 2));

        assertThat(closes).containsOnlyKeys(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 3));
        assertThat(closes.get(LocalDate.of(2026, 12, 2))).isEqualByComparingTo(new BigDecimal("331.25"));
    }
}
