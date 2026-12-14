package com.dailyfinance.api.market;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

public interface QuoteRepository {

    List<Quote> findAll();

    Map<String, Quote> findBySymbols(Collection<String> symbols);

    NavigableMap<LocalDate, BigDecimal> findCloses(String symbol, LocalDate from);
}
