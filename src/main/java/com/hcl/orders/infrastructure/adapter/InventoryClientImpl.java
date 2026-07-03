package com.hcl.orders.infrastructure.adapter;

import com.hcl.orders.exception.InventoryServiceException;
import com.hcl.orders.infrastructure.adapter.dto.StockCheckRequest;
import com.hcl.orders.infrastructure.adapter.dto.StockCheckResponse;
import com.hcl.orders.infrastructure.adapter.dto.StockReservationRequest;
import com.hcl.orders.infrastructure.adapter.dto.StockReleaseRequest;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryClientImpl implements InventoryClient {

    private final RestTemplate restTemplate;

    @Value("${inventory.service.base-url}")
    private String inventoryBaseUrl;

    @Override
    @CircuitBreaker(name = "inventoryService", fallbackMethod = "checkStockFallback")
    @Retry(name = "inventoryService")
    public StockCheckResponse checkStock(StockCheckRequest request) {
        log.debug("Checking stock availability for {} items", request.getItems().size());
        return restTemplate.postForObject(
                inventoryBaseUrl + "/inventory/check",
                request,
                StockCheckResponse.class);
    }

    @Override
    @CircuitBreaker(name = "inventoryService", fallbackMethod = "reserveStockFallback")
    @Retry(name = "inventoryService")
    public void reserveStock(StockReservationRequest request) {
        log.debug("Reserving stock for order: {}", request.getOrderId());
        restTemplate.postForObject(
                inventoryBaseUrl + "/inventory/reserve",
                request,
                Void.class);
    }

    @Override
    @CircuitBreaker(name = "inventoryService", fallbackMethod = "releaseStockFallback")
    @Retry(name = "inventoryService")
    public void releaseStock(StockReleaseRequest request) {
        log.debug("Releasing stock for order: {}", request.getOrderId());
        restTemplate.postForObject(
                inventoryBaseUrl + "/inventory/release",
                request,
                Void.class);
    }

    private StockCheckResponse checkStockFallback(StockCheckRequest request, Exception ex) {
        log.error("Inventory service unavailable during stock check: {}", ex.getMessage());
        throw new InventoryServiceException("Inventory service unavailable during stock check");
    }

    private void reserveStockFallback(StockReservationRequest request, Exception ex) {
        log.error("Inventory service unavailable during stock reservation for order {}: {}",
                request.getOrderId(), ex.getMessage());
        throw new InventoryServiceException("Inventory service unavailable during stock reservation");
    }

    private void releaseStockFallback(StockReleaseRequest request, Exception ex) {
        log.error("Inventory service unavailable during stock release for order {}: {}",
                request.getOrderId(), ex.getMessage());
        throw new InventoryServiceException("Inventory service unavailable during stock release");
    }
}
