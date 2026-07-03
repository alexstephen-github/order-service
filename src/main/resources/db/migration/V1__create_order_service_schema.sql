-- ============================================================================
-- V1: Create Order Service schema
-- ============================================================================

CREATE TABLE orders (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id  VARCHAR(255) NOT NULL,
    status       VARCHAR(20)  NOT NULL
                   CHECK (status IN ('PENDING','CONFIRMED','SHIPPED','DELIVERED','CANCELLED')),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    cancelled_at TIMESTAMPTZ  NULL
);

CREATE INDEX idx_orders_customer_id      ON orders (customer_id);
CREATE INDEX idx_orders_customer_status  ON orders (customer_id, status);
CREATE INDEX idx_orders_customer_created ON orders (customer_id, created_at DESC);

-- ============================================================================

CREATE TABLE order_line_items (
    id          UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id    UUID          NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id  VARCHAR(100)  NOT NULL,
    quantity    INTEGER       NOT NULL CHECK (quantity > 0),
    unit_price  DECIMAL(12,2) NOT NULL CHECK (unit_price > 0)
);

CREATE INDEX idx_line_items_order_id ON order_line_items (order_id);
