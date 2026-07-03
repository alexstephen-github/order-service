package com.hcl.orders.domain.service;

import com.hcl.orders.api.dto.CreateOrderRequest;
import com.hcl.orders.api.dto.LineItemRequest;
import com.hcl.orders.api.dto.OrderResponse;
import com.hcl.orders.api.mapper.OrderMapper;
import com.hcl.orders.domain.model.LineItem;
import com.hcl.orders.domain.model.Order;
import com.hcl.orders.domain.model.OrderStatus;
import com.hcl.orders.domain.repository.OrderRepository;
import com.hcl.orders.domain.service.impl.OrderServiceImpl;
import com.hcl.orders.exception.InvalidOrderStatusTransitionException;
import com.hcl.orders.exception.InventoryServiceException;
import com.hcl.orders.exception.OrderNotFoundException;
import com.hcl.orders.exception.StockUnavailableException;
import com.hcl.orders.infrastructure.adapter.InventoryClient;
import com.hcl.orders.infrastructure.adapter.dto.StockCheckRequest;
import com.hcl.orders.infrastructure.adapter.dto.StockCheckResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrderServiceImpl")
class OrderServiceImplTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderMapper orderMapper;
    @Mock private InventoryClient inventoryClient;

    @InjectMocks
    private OrderServiceImpl orderService;

    private static final String CUSTOMER_ID = "cust-001";
    private static final UUID ORDER_ID = UUID.randomUUID();

    @Nested
    @DisplayName("createOrder")
    class CreateOrder {

        private CreateOrderRequest request;
        private Order pendingOrder;
        private Order confirmedOrder;
        private OrderResponse expectedResponse;

        @BeforeEach
        void setUp() {
            request = new CreateOrderRequest(List.of(
                    new LineItemRequest("prod-abc", 2, new BigDecimal("29.99"))
            ));

            pendingOrder = Order.builder()
                    .id(ORDER_ID)
                    .customerId(CUSTOMER_ID)
                    .status(OrderStatus.PENDING)
                    .items(List.of())
                    .build();

            confirmedOrder = Order.builder()
                    .id(ORDER_ID)
                    .customerId(CUSTOMER_ID)
                    .status(OrderStatus.CONFIRMED)
                    .items(List.of())
                    .build();

            expectedResponse = OrderResponse.builder()
                    .orderId(ORDER_ID)
                    .customerId(CUSTOMER_ID)
                    .status(OrderStatus.CONFIRMED)
                    .items(List.of())
                    .createdAt(OffsetDateTime.now())
                    .updatedAt(OffsetDateTime.now())
                    .build();
        }

        @Test
        @DisplayName("should create order and return CONFIRMED when all items in stock")
        void shouldCreateConfirmedOrderWhenStockAvailable() {
            when(inventoryClient.checkStock(any())).thenReturn(new StockCheckResponse(true, List.of()));
            when(orderMapper.toLineItems(any())).thenReturn(List.of());
            when(orderRepository.save(any())).thenReturn(pendingOrder).thenReturn(confirmedOrder);
            when(orderMapper.toResponse(confirmedOrder)).thenReturn(expectedResponse);

            OrderResponse result = orderService.createOrder(request, CUSTOMER_ID);

            assertThat(result.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
            verify(inventoryClient).checkStock(any(StockCheckRequest.class));
            verify(inventoryClient).reserveStock(any());
            verify(orderRepository, times(2)).save(any(Order.class));
        }

        @Test
        @DisplayName("should throw StockUnavailableException when item out of stock")
        void shouldThrowWhenItemOutOfStock() {
            when(inventoryClient.checkStock(any()))
                    .thenReturn(new StockCheckResponse(false, List.of("prod-abc")));

            assertThatThrownBy(() -> orderService.createOrder(request, CUSTOMER_ID))
                    .isInstanceOf(StockUnavailableException.class)
                    .satisfies(ex -> {
                        assertThat(((StockUnavailableException) ex).getUnavailableItems())
                                .containsExactly("prod-abc");
                    });

            verify(inventoryClient, never()).reserveStock(any());
            verify(orderRepository, never()).save(any());
        }

        @Test
        @DisplayName("should throw InventoryServiceException when Inventory Service is down")
        void shouldThrowWhenInventoryServiceDown() {
            when(inventoryClient.checkStock(any()))
                    .thenThrow(new InventoryServiceException("Inventory service unavailable"));

            assertThatThrownBy(() -> orderService.createOrder(request, CUSTOMER_ID))
                    .isInstanceOf(InventoryServiceException.class);
        }

        @Test
        @DisplayName("should rollback PENDING order when reservation fails")
        void shouldRollbackWhenReservationFails() {
            when(inventoryClient.checkStock(any())).thenReturn(new StockCheckResponse(true, List.of()));
            when(orderMapper.toLineItems(any())).thenReturn(List.of());
            when(orderRepository.save(any())).thenReturn(pendingOrder);
            doThrow(new InventoryServiceException("Reservation failed"))
                    .when(inventoryClient).reserveStock(any());

            assertThatThrownBy(() -> orderService.createOrder(request, CUSTOMER_ID))
                    .isInstanceOf(InventoryServiceException.class);
        }
    }

    @Nested
    @DisplayName("cancelOrder")
    class CancelOrder {

        private Order confirmedOrder;
        private Order cancelledOrder;
        private OrderResponse cancelledResponse;

        @BeforeEach
        void setUp() {
            confirmedOrder = Order.builder()
                    .id(ORDER_ID)
                    .customerId(CUSTOMER_ID)
                    .status(OrderStatus.CONFIRMED)
                    .items(List.of(LineItem.builder()
                            .productId("prod-abc").quantity(2)
                            .unitPrice(new BigDecimal("29.99")).build()))
                    .build();

            cancelledOrder = Order.builder()
                    .id(ORDER_ID)
                    .customerId(CUSTOMER_ID)
                    .status(OrderStatus.CANCELLED)
                    .cancelledAt(OffsetDateTime.now())
                    .items(List.of())
                    .build();

            cancelledResponse = OrderResponse.builder()
                    .orderId(ORDER_ID)
                    .status(OrderStatus.CANCELLED)
                    .cancelledAt(OffsetDateTime.now())
                    .build();
        }

        @Test
        @DisplayName("should cancel CONFIRMED order and release stock")
        void shouldCancelConfirmedOrderAndReleaseStock() {
            when(orderRepository.findByIdAndCustomerId(ORDER_ID, CUSTOMER_ID))
                    .thenReturn(Optional.of(confirmedOrder));
            when(orderRepository.save(any())).thenReturn(cancelledOrder);
            when(orderMapper.toResponse(cancelledOrder)).thenReturn(cancelledResponse);

            OrderResponse result = orderService.cancelOrder(ORDER_ID, CUSTOMER_ID);

            assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
            verify(inventoryClient).releaseStock(any());
        }

        @Test
        @DisplayName("should cancel PENDING order without releasing stock")
        void shouldCancelPendingOrderWithoutReleasingStock() {
            Order pendingOrder = Order.builder()
                    .id(ORDER_ID).customerId(CUSTOMER_ID)
                    .status(OrderStatus.PENDING).items(List.of()).build();
            when(orderRepository.findByIdAndCustomerId(ORDER_ID, CUSTOMER_ID))
                    .thenReturn(Optional.of(pendingOrder));
            when(orderRepository.save(any())).thenReturn(cancelledOrder);
            when(orderMapper.toResponse(any())).thenReturn(cancelledResponse);

            orderService.cancelOrder(ORDER_ID, CUSTOMER_ID);

            verify(inventoryClient, never()).releaseStock(any());
        }

        @Test
        @DisplayName("should throw OrderNotFoundException when order does not exist")
        void shouldThrowWhenOrderNotFound() {
            when(orderRepository.findByIdAndCustomerId(ORDER_ID, CUSTOMER_ID))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderService.cancelOrder(ORDER_ID, CUSTOMER_ID))
                    .isInstanceOf(OrderNotFoundException.class);
        }

        @Test
        @DisplayName("should throw InvalidOrderStatusTransitionException for SHIPPED order")
        void shouldThrowForShippedOrder() {
            Order shippedOrder = Order.builder()
                    .id(ORDER_ID).customerId(CUSTOMER_ID)
                    .status(OrderStatus.SHIPPED).items(List.of()).build();
            when(orderRepository.findByIdAndCustomerId(ORDER_ID, CUSTOMER_ID))
                    .thenReturn(Optional.of(shippedOrder));

            assertThatThrownBy(() -> orderService.cancelOrder(ORDER_ID, CUSTOMER_ID))
                    .isInstanceOf(InvalidOrderStatusTransitionException.class);
        }

        @Test
        @DisplayName("should proceed with cancellation even if stock release fails")
        void shouldCancelEvenIfStockReleaseFails() {
            when(orderRepository.findByIdAndCustomerId(ORDER_ID, CUSTOMER_ID))
                    .thenReturn(Optional.of(confirmedOrder));
            when(orderRepository.save(any())).thenReturn(cancelledOrder);
            when(orderMapper.toResponse(any())).thenReturn(cancelledResponse);
            doThrow(new InventoryServiceException("Release failed"))
                    .when(inventoryClient).releaseStock(any());

            OrderResponse result = orderService.cancelOrder(ORDER_ID, CUSTOMER_ID);

            assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        }
    }

    @Nested
    @DisplayName("getOrderById")
    class GetOrderById {

        @Test
        @DisplayName("should return order when found for customer")
        void shouldReturnOrderWhenFound() {
            Order order = Order.builder().id(ORDER_ID).customerId(CUSTOMER_ID)
                    .status(OrderStatus.CONFIRMED).items(List.of()).build();
            OrderResponse expectedResponse = OrderResponse.builder().orderId(ORDER_ID)
                    .status(OrderStatus.CONFIRMED).build();
            when(orderRepository.findByIdAndCustomerId(ORDER_ID, CUSTOMER_ID))
                    .thenReturn(Optional.of(order));
            when(orderMapper.toResponse(order)).thenReturn(expectedResponse);

            OrderResponse result = orderService.getOrderById(ORDER_ID, CUSTOMER_ID);

            assertThat(result.getOrderId()).isEqualTo(ORDER_ID);
        }

        @Test
        @DisplayName("should throw OrderNotFoundException when order not owned by customer")
        void shouldThrowWhenOrderNotOwnedByCustomer() {
            when(orderRepository.findByIdAndCustomerId(ORDER_ID, CUSTOMER_ID))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderService.getOrderById(ORDER_ID, CUSTOMER_ID))
                    .isInstanceOf(OrderNotFoundException.class);
        }
    }
}
