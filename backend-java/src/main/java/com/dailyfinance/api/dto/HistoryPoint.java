package com.dailyfinance.api.dto;

import java.math.BigDecimal;

public record HistoryPoint(String date, BigDecimal value) {
}
