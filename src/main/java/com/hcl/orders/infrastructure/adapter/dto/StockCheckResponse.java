package com.hcl.orders.infrastructure.adapter.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StockCheckResponse {
    private boolean allAvailable;
    private List<String> unavailableItems;

    public List<String> getUnavailableItems() {
        return unavailableItems != null ? unavailableItems : Collections.emptyList();
    }
}
