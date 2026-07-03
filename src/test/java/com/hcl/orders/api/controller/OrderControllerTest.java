package com.hcl.orders.api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hcl.orders.api.dto.CreateOrderRequest;
import com.hcl.orders.api.dto.LineItemRequest;
import com.hcl.orders.api.dto.OrderResponse;
import com.hcl.orders.domain.model.OrderStatus;
import com.hcl.orders.domain.service.OrderService;
import com.hcl.orders.exception.GlobalExceptionHandler;
import com.hcl.orders.exception.InvalidOrderStatusTransitionException;
import com.hcl.orders.exception.OrderNotFoundException;
import com.hcl.orders.exception.StockUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
@Import(GlobalExceptionHandler.class)
@DisplayName("OrderController")
class OrderControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean  private OrderService orderService;
    @MockBean  private JwtDecoder jwtDecoder;

    private static final String CUSTOMER_ID = "cust-001";
    private static final UUID ORDER_ID = UUID.randomUUID();

    private Jwt mockJwt() {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(CUSTOMER_ID)
                .build();
    }

    @Nested
    @DisplayName("POST /api/v1/orders")
    class CreateOrder {

        @Test
        @DisplayName("should return 201 when order is created successfully")
        void shouldReturn201WhenOrderCreated() throws Exception {
            CreateOrderRequest request = new CreateOrderRequest(List.of(
                    new LineItemRequest("prod-abc", 2, new BigDecimal("29.99"))));
            OrderResponse response = OrderResponse.builder()
                    .orderId(ORDER_ID).customerId(CUSTOMER_ID)
                    .status(OrderStatus.CONFIRMED).items(List.of())
                    .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();

            when(orderService.createOrder(any(), eq(CUSTOMER_ID))).thenReturn(response);

            mockMvc.perform(post("/api/v1/orders")
                            .with(jwt().jwt(mockJwt()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()))
                    .andExpect(header().exists("Location"));
        }

        @Test
        @DisplayName("should return 400 when items are out of stock")
        void shouldReturn400WhenOutOfStock() throws Exception {
            CreateOrderRequest request = new CreateOrderRequest(List.of(
                    new LineItemRequest("prod-oos", 1, new BigDecimal("9.99"))));
            when(orderService.createOrder(any(), any()))
                    .thenThrow(new StockUnavailableException(List.of("prod-oos")));

            mockMvc.perform(post("/api/v1/orders")
                            .with(jwt().jwt(mockJwt()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ORD_001"))
                    .andExpect(jsonPath("$.details[0]").value("prod-oos"));
        }

        @Test
        @DisplayName("should return 422 when request body is invalid")
        void shouldReturn422ForInvalidRequest() throws Exception {
            CreateOrderRequest request = new CreateOrderRequest(List.of());

            mockMvc.perform(post("/api/v1/orders")
                            .with(jwt().jwt(mockJwt()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("VAL_002"));
        }

        @Test
        @DisplayName("should return 4xx when no JWT token provided (401 in production, 403 in @WebMvcTest slice)")
        void shouldReturn4xxWithNoToken() throws Exception {
            CreateOrderRequest request = new CreateOrderRequest(List.of(
                    new LineItemRequest("prod-abc", 1, new BigDecimal("9.99"))));

            mockMvc.perform(post("/api/v1/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().is4xxClientError());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/orders/{orderId}")
    class GetOrderById {

        @Test
        @DisplayName("should return 200 with order details")
        void shouldReturn200WithOrderDetails() throws Exception {
            OrderResponse response = OrderResponse.builder()
                    .orderId(ORDER_ID).customerId(CUSTOMER_ID)
                    .status(OrderStatus.CONFIRMED).items(List.of())
                    .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
            when(orderService.getOrderById(ORDER_ID, CUSTOMER_ID)).thenReturn(response);

            mockMvc.perform(get("/api/v1/orders/{orderId}", ORDER_ID)
                            .with(jwt().jwt(mockJwt())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));
        }

        @Test
        @DisplayName("should return 404 when order not found")
        void shouldReturn404WhenNotFound() throws Exception {
            when(orderService.getOrderById(ORDER_ID, CUSTOMER_ID))
                    .thenThrow(new OrderNotFoundException(ORDER_ID));

            mockMvc.perform(get("/api/v1/orders/{orderId}", ORDER_ID)
                            .with(jwt().jwt(mockJwt())))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ORD_002"));
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/orders/{orderId}/cancel")
    class CancelOrder {

        @Test
        @DisplayName("should return 200 when order is cancelled")
        void shouldReturn200WhenCancelled() throws Exception {
            OrderResponse response = OrderResponse.builder()
                    .orderId(ORDER_ID).customerId(CUSTOMER_ID)
                    .status(OrderStatus.CANCELLED).items(List.of())
                    .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now())
                    .cancelledAt(OffsetDateTime.now()).build();
            when(orderService.cancelOrder(ORDER_ID, CUSTOMER_ID)).thenReturn(response);

            mockMvc.perform(patch("/api/v1/orders/{orderId}/cancel", ORDER_ID)
                            .with(jwt().jwt(mockJwt())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.cancelledAt").isNotEmpty());
        }

        @Test
        @DisplayName("should return 409 for invalid status transition")
        void shouldReturn409ForInvalidTransition() throws Exception {
            when(orderService.cancelOrder(ORDER_ID, CUSTOMER_ID))
                    .thenThrow(new InvalidOrderStatusTransitionException(OrderStatus.SHIPPED));

            mockMvc.perform(patch("/api/v1/orders/{orderId}/cancel", ORDER_ID)
                            .with(jwt().jwt(mockJwt())))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ORD_003"));
        }

        @Test
        @DisplayName("should return 404 when order does not exist")
        void shouldReturn404WhenOrderNotFound() throws Exception {
            when(orderService.cancelOrder(ORDER_ID, CUSTOMER_ID))
                    .thenThrow(new OrderNotFoundException(ORDER_ID));

            mockMvc.perform(patch("/api/v1/orders/{orderId}/cancel", ORDER_ID)
                            .with(jwt().jwt(mockJwt())))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ORD_002"));
        }
    }
}
