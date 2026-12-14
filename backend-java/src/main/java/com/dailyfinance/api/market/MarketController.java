package com.dailyfinance.api.market;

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
    public List<Quote> prices() {
        return quoteRepository.findAll();
    }

    @PostMapping("/refresh")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RefreshResponse refresh(@AuthenticationPrincipal Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        return new RefreshResponse(publisher.publish(portfolioService.marketSymbols(userId)));
    }

    public record RefreshResponse(List<String> symbols) {
    }
}
