package com.dailyfinance.api.controller;

import com.dailyfinance.api.dto.AssetRequest;
import com.dailyfinance.api.dto.AssetResponse;
import com.dailyfinance.api.dto.PortfolioSummary;
import com.dailyfinance.api.service.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
    public PortfolioSummary getPortfolioSummary() {
        return portfolioService.getPortfolioSummary();
    }

    @GetMapping("/assets")
    public List<AssetResponse> getAllAssets() {
        return portfolioService.getAllAssets();
    }

    @GetMapping("/assets/{id}")
    public AssetResponse getAssetById(@PathVariable Long id) {
        return portfolioService.getAssetById(id);
    }

    @PostMapping("/assets")
    @ResponseStatus(HttpStatus.CREATED)
    public AssetResponse createAsset(@Valid @RequestBody AssetRequest request) {
        return portfolioService.createAsset(request);
    }

    @PutMapping("/assets/{id}")
    public AssetResponse updateAsset(@PathVariable Long id, @Valid @RequestBody AssetRequest request) {
        return portfolioService.updateAsset(id, request);
    }

    @DeleteMapping("/assets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAsset(@PathVariable Long id) {
        portfolioService.deleteAsset(id);
    }
}
