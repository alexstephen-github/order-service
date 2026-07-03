package com.hcl.orders.domain.repository;

import com.hcl.orders.domain.model.Order;
import com.hcl.orders.domain.model.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findByIdAndCustomerId(UUID id, String customerId);

    Page<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId, Pageable pageable);

    Page<Order> findByCustomerIdAndStatusOrderByCreatedAtDesc(
            String customerId, OrderStatus status, Pageable pageable);

    Page<Order> findByCustomerIdAndCreatedAtBetweenOrderByCreatedAtDesc(
            String customerId, OffsetDateTime from, OffsetDateTime to, Pageable pageable);

    Page<Order> findByCustomerIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
            String customerId, OrderStatus status, OffsetDateTime from, OffsetDateTime to, Pageable pageable);
}
