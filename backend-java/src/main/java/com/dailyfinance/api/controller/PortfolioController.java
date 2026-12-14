package com.dailyfinance.api.controller;

import com.dailyfinance.api.dto.AssetRequest;
import com.dailyfinance.api.dto.AssetResponse;
import com.dailyfinance.api.dto.PortfolioSummary;
import com.dailyfinance.api.service.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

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
    public ResponseEntity<?> getAssetById(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(portfolioService.getAssetById(id));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/assets")
    public ResponseEntity<AssetResponse> createAsset(@Valid @RequestBody AssetRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(portfolioService.createAsset(request));
    }

    @PutMapping("/assets/{id}")
    public ResponseEntity<?> updateAsset(@PathVariable Long id, @Valid @RequestBody AssetRequest request) {
        try {
            return ResponseEntity.ok(portfolioService.updateAsset(id, request));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/assets/{id}")
    public ResponseEntity<?> deleteAsset(@PathVariable Long id) {
        try {
            portfolioService.deleteAsset(id);
            return ResponseEntity.noContent().build();
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }
}
