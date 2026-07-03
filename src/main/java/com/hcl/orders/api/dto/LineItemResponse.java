package com.hcl.orders.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LineItemResponse {
    private String productId;
    private Integer quantity;
    private BigDecimal unitPrice;
}
