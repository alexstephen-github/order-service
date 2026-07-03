package com.hcl.orders.api.controller;

import com.hcl.orders.api.dto.CreateOrderRequest;
import com.hcl.orders.api.dto.OrderPageResponse;
import com.hcl.orders.api.dto.OrderResponse;
import com.hcl.orders.domain.model.OrderStatus;
import com.hcl.orders.domain.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Orders", description = "Order placement, retrieval, and lifecycle management")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final OrderService orderService;

    @PostMapping
    @Operation(summary = "Create a new order", operationId = "createOrder")
    @ApiResponse(responseCode = "201", description = "Order created and confirmed successfully")
    @ApiResponse(responseCode = "400", description = "One or more items are out of stock")
    @ApiResponse(responseCode = "422", description = "Request body validation failure")
    @ApiResponse(responseCode = "503", description = "Inventory service unavailable")
    public ResponseEntity<OrderResponse> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        log.info("POST /api/v1/orders — creating order");
        String customerId = jwt.getSubject();
        OrderResponse response = orderService.createOrder(request, customerId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{orderId}")
                .buildAndExpand(response.getOrderId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    @Operation(summary = "List orders for the authenticated customer", operationId = "listOrders")
    @ApiResponse(responseCode = "200", description = "Paginated list of orders")
    public ResponseEntity<OrderPageResponse> listOrders(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "Filter by order status")
            @RequestParam(required = false) OrderStatus status,
            @Parameter(description = "Filter from date (YYYY-MM-DD, inclusive)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @Parameter(description = "Filter to date (YYYY-MM-DD, inclusive)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        String customerId = jwt.getSubject();
        int effectiveSize = Math.min(size, MAX_PAGE_SIZE);
        OrderPageResponse response = orderService.listOrders(
                customerId, status, createdFrom, createdTo,
                PageRequest.of(page, effectiveSize));
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get order by ID", operationId = "getOrderById")
    @ApiResponse(responseCode = "200", description = "Order found")
    @ApiResponse(responseCode = "404", description = "Order not found")
    public ResponseEntity<OrderResponse> getOrderById(
            @PathVariable UUID orderId,
            @AuthenticationPrincipal Jwt jwt) {
        log.debug("GET /api/v1/orders/{}", orderId);
        String customerId = jwt.getSubject();
        return ResponseEntity.ok(orderService.getOrderById(orderId, customerId));
    }

    @PatchMapping("/{orderId}/cancel")
    @Operation(summary = "Cancel an order", operationId = "cancelOrder")
    @ApiResponse(responseCode = "200", description = "Order cancelled successfully")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "409", description = "Order cannot be cancelled in current status")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable UUID orderId,
            @AuthenticationPrincipal Jwt jwt) {
        log.info("PATCH /api/v1/orders/{}/cancel", orderId);
        String customerId = jwt.getSubject();
        return ResponseEntity.ok(orderService.cancelOrder(orderId, customerId));
    }
}
