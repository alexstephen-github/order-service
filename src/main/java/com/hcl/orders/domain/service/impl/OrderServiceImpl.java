package com.hcl.orders.domain.service.impl;

import com.hcl.orders.api.dto.CreateOrderRequest;
import com.hcl.orders.api.dto.OrderPageResponse;
import com.hcl.orders.api.dto.OrderResponse;
import com.hcl.orders.api.mapper.OrderMapper;
import com.hcl.orders.domain.model.LineItem;
import com.hcl.orders.domain.model.Order;
import com.hcl.orders.domain.model.OrderStatus;
import com.hcl.orders.domain.repository.OrderRepository;
import com.hcl.orders.domain.service.OrderService;
import com.hcl.orders.exception.InventoryServiceException;
import com.hcl.orders.exception.InvalidOrderStatusTransitionException;
import com.hcl.orders.exception.OrderNotFoundException;
import com.hcl.orders.exception.StockUnavailableException;
import com.hcl.orders.infrastructure.adapter.InventoryClient;
import com.hcl.orders.infrastructure.adapter.dto.StockCheckRequest;
import com.hcl.orders.infrastructure.adapter.dto.StockCheckResponse;
import com.hcl.orders.infrastructure.adapter.dto.StockReleaseRequest;
import com.hcl.orders.infrastructure.adapter.dto.StockReservationRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final OrderMapper orderMapper;
    private final InventoryClient inventoryClient;

    @Override
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request, String customerId) {
        log.info("Creating order for customer: {}", customerId);

        // Step 1: Check stock availability
        List<StockCheckRequest.Item> checkItems = request.getItems().stream()
                .map(i -> new StockCheckRequest.Item(i.getProductId(), i.getQuantity()))
                .toList();
        StockCheckResponse checkResponse = inventoryClient.checkStock(new StockCheckRequest(checkItems));

        if (!checkResponse.isAllAvailable()) {
            throw new StockUnavailableException(checkResponse.getUnavailableItems());
        }

        // Step 2: Persist order as PENDING
        List<LineItem> lineItems = orderMapper.toLineItems(request.getItems());
        Order order = Order.builder()
                .customerId(customerId)
                .status(OrderStatus.PENDING)
                .items(lineItems)
                .build();
        lineItems.forEach(item -> item.setOrder(order));
        Order savedOrder = orderRepository.save(order);

        // Step 3: Reserve stock — if this fails the TX rolls back the PENDING order
        List<StockReservationRequest.Item> reserveItems = request.getItems().stream()
                .map(i -> new StockReservationRequest.Item(i.getProductId(), i.getQuantity()))
                .toList();
        try {
            inventoryClient.reserveStock(new StockReservationRequest(savedOrder.getId().toString(), reserveItems));
        } catch (InventoryServiceException ex) {
            log.error("Stock reservation failed for order {}: {}", savedOrder.getId(), ex.getMessage());
            throw ex;
        }

        // Step 4: Transition to CONFIRMED
        savedOrder.setStatus(OrderStatus.CONFIRMED);
        savedOrder = orderRepository.save(savedOrder);

        log.info("Order {} created with status CONFIRMED for customer {}", savedOrder.getId(), customerId);
        return orderMapper.toResponse(savedOrder);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrderById(UUID orderId, String customerId) {
        log.debug("Fetching order {} for customer {}", orderId, customerId);
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
        return orderMapper.toResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderPageResponse listOrders(String customerId, OrderStatus status,
                                         LocalDate createdFrom, LocalDate createdTo,
                                         Pageable pageable) {
        log.debug("Listing orders for customer {} | status={} createdFrom={} createdTo={}",
                customerId, status, createdFrom, createdTo);

        OffsetDateTime from = createdFrom != null
                ? createdFrom.atStartOfDay().atOffset(ZoneOffset.UTC) : null;
        OffsetDateTime to = createdTo != null
                ? createdTo.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC) : null;

        Page<Order> orders;
        if (status != null && from != null) {
            orders = orderRepository.findByCustomerIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
                    customerId, status, from, to != null ? to : OffsetDateTime.MAX, pageable);
        } else if (status != null) {
            orders = orderRepository.findByCustomerIdAndStatusOrderByCreatedAtDesc(
                    customerId, status, pageable);
        } else if (from != null) {
            orders = orderRepository.findByCustomerIdAndCreatedAtBetweenOrderByCreatedAtDesc(
                    customerId, from, to != null ? to : OffsetDateTime.MAX, pageable);
        } else {
            orders = orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId, pageable);
        }

        return OrderPageResponse.from(orders.map(orderMapper::toResponse));
    }

    @Override
    @Transactional
    public OrderResponse cancelOrder(UUID orderId, String customerId) {
        log.info("Cancelling order {} for customer {}", orderId, customerId);

        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        if (!order.getStatus().isCancellable()) {
            throw new InvalidOrderStatusTransitionException(order.getStatus());
        }

        boolean wasConfirmed = order.getStatus() == OrderStatus.CONFIRMED;

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(OffsetDateTime.now());
        Order cancelledOrder = orderRepository.save(order);

        // Best-effort stock release — do NOT fail the cancellation on Inventory Service errors
        if (wasConfirmed) {
            List<StockReleaseRequest.Item> releaseItems = order.getItems().stream()
                    .map(i -> new StockReleaseRequest.Item(i.getProductId(), i.getQuantity()))
                    .toList();
            try {
                inventoryClient.releaseStock(new StockReleaseRequest(orderId.toString(), releaseItems));
                log.info("Stock released for order {}", orderId);
            } catch (Exception ex) {
                log.error("Failed to release stock for order {} — manual reconciliation required: {}",
                        orderId, ex.getMessage());
            }
        }

        log.info("Order {} cancelled", orderId);
        return orderMapper.toResponse(cancelledOrder);
    }
}
