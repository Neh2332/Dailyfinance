package com.dailyfinance.api.controller;

import com.dailyfinance.api.dto.AssetRequest;
import com.dailyfinance.api.dto.AssetResponse;
import com.dailyfinance.api.dto.PortfolioSummary;
import com.dailyfinance.api.service.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class PortfolioController {

    private final PortfolioService portfolioService;

    public PortfolioController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @GetMapping("/portfolio/summary")
    public PortfolioSummary getPortfolioSummary(@AuthenticationPrincipal Jwt jwt) {
        return portfolioService.getPortfolioSummary(CurrentUser.id(jwt));
    }

    @GetMapping("/assets")
    public List<AssetResponse> getAllAssets(@AuthenticationPrincipal Jwt jwt) {
        return portfolioService.getAllAssets(CurrentUser.id(jwt));
    }

    @GetMapping("/assets/{id}")
    public AssetResponse getAssetById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return portfolioService.getAssetById(CurrentUser.id(jwt), id);
    }

    @PostMapping("/assets")
    @ResponseStatus(HttpStatus.CREATED)
    public AssetResponse createAsset(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AssetRequest request) {
        return portfolioService.createAsset(CurrentUser.id(jwt), request);
    }

    @PutMapping("/assets/{id}")
    public AssetResponse updateAsset(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                     @Valid @RequestBody AssetRequest request) {
        return portfolioService.updateAsset(CurrentUser.id(jwt), id, request);
    }

    @DeleteMapping("/assets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAsset(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        portfolioService.deleteAsset(CurrentUser.id(jwt), id);
    }
}
