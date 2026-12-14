package com.dailyfinance.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;

@Configuration
public class AwsConfig {

    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(5);

    @Bean
    DynamoDbClient dynamoDbClient(AwsProperties properties) {
        return configure(DynamoDbClient.builder(), properties).build();
    }

    @Bean
    SqsClient sqsClient(AwsProperties properties) {
        return configure(SqsClient.builder(), properties).build();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    private static <B extends AwsClientBuilder<B, ?>> B configure(B builder, AwsProperties properties) {
        builder.region(Region.of(properties.region()))
            .overrideConfiguration(ClientOverrideConfiguration.builder().apiCallTimeout(CALL_TIMEOUT).build());
        if (properties.usesLocalEndpoint()) {
            builder.endpointOverride(URI.create(properties.endpoint()))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        }
        return builder;
    }
}
