package com.hcl.orders.api.mapper;

import com.hcl.orders.api.dto.LineItemRequest;
import com.hcl.orders.api.dto.LineItemResponse;
import com.hcl.orders.api.dto.OrderResponse;
import com.hcl.orders.domain.model.LineItem;
import com.hcl.orders.domain.model.Order;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface OrderMapper {

    @Mapping(target = "orderId", source = "id")
    OrderResponse toResponse(Order order);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "order", ignore = true)
    LineItem toLineItem(LineItemRequest request);

    List<LineItem> toLineItems(List<LineItemRequest> requests);

    LineItemResponse toLineItemResponse(LineItem lineItem);

    List<LineItemResponse> toLineItemResponses(List<LineItem> items);
}
