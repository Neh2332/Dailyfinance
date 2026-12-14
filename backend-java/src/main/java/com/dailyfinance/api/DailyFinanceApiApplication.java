package com.dailyfinance.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class DailyFinanceApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(DailyFinanceApiApplication.class, args);
    }
}
