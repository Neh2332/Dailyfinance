package com.dailyfinance.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DailyFinanceApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(DailyFinanceApiApplication.class, args);
    }
}
