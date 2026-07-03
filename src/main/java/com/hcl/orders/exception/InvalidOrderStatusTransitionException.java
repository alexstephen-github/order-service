package com.hcl.orders.exception;

import com.hcl.orders.domain.model.OrderStatus;

public class InvalidOrderStatusTransitionException extends RuntimeException {

    public InvalidOrderStatusTransitionException(OrderStatus currentStatus) {
        super("Order cannot be cancelled in current status: " + currentStatus);
    }
}
