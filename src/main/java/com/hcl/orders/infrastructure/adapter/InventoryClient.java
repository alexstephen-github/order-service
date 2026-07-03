package com.hcl.orders.infrastructure.adapter;

import com.hcl.orders.infrastructure.adapter.dto.StockCheckRequest;
import com.hcl.orders.infrastructure.adapter.dto.StockCheckResponse;
import com.hcl.orders.infrastructure.adapter.dto.StockReservationRequest;
import com.hcl.orders.infrastructure.adapter.dto.StockReleaseRequest;

public interface InventoryClient {

    StockCheckResponse checkStock(StockCheckRequest request);

    void reserveStock(StockReservationRequest request);

    void releaseStock(StockReleaseRequest request);
}
