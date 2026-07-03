package com.hcl.orders.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LineItemRequest {

    @NotBlank(message = "productId must not be blank")
    @Size(max = 100, message = "productId must not exceed 100 characters")
    private String productId;

    @Min(value = 1, message = "quantity must be at least 1")
    private Integer quantity;

    @DecimalMin(value = "0.01", message = "unitPrice must be greater than 0")
    private BigDecimal unitPrice;
}
