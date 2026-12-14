package com.dailyfinance.api.market;

import com.dailyfinance.api.controller.CurrentUser;
import com.dailyfinance.api.service.PortfolioService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/market")
public class MarketController {

    private final QuoteRepository quoteRepository;
    private final PriceRefreshPublisher publisher;
    private final PortfolioService portfolioService;

    public MarketController(QuoteRepository quoteRepository, PriceRefreshPublisher publisher,
                            PortfolioService portfolioService) {
        this.quoteRepository = quoteRepository;
        this.publisher = publisher;
        this.portfolioService = portfolioService;
    }

    @GetMapping("/prices")
    public List<Quote> prices(@AuthenticationPrincipal Jwt jwt) {
        Set<String> symbols = portfolioService.marketSymbols(CurrentUser.id(jwt)).keySet();
        Map<String, Quote> quotes = quoteRepository.findBySymbols(symbols);
        return symbols.stream().map(quotes::get).filter(Objects::nonNull).toList();
    }

    @PostMapping("/refresh")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RefreshResponse refresh(@AuthenticationPrincipal Jwt jwt) {
        return new RefreshResponse(publisher.publish(portfolioService.marketSymbols(CurrentUser.id(jwt))));
    }

    public record RefreshResponse(List<String> symbols) {
    }
}
