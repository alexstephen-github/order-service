package com.hcl.orders.domain.service;

import com.hcl.orders.api.dto.CreateOrderRequest;
import com.hcl.orders.api.dto.OrderPageResponse;
import com.hcl.orders.api.dto.OrderResponse;
import com.hcl.orders.domain.model.OrderStatus;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.UUID;

public interface OrderService {

    OrderResponse createOrder(CreateOrderRequest request, String customerId);

    OrderResponse getOrderById(UUID orderId, String customerId);

    OrderPageResponse listOrders(String customerId, OrderStatus status,
                                  LocalDate createdFrom, LocalDate createdTo,
                                  Pageable pageable);

    OrderResponse cancelOrder(UUID orderId, String customerId);
}
