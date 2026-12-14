package com.dailyfinance.api.market;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.NavigableMap;

public interface QuoteRepository {

    Map<String, Quote> findBySymbols(Collection<String> symbols);

    NavigableMap<LocalDate, BigDecimal> findCloses(String symbol, LocalDate from);
}
