package com.hcl.orders.exception;

import java.util.List;

public class StockUnavailableException extends RuntimeException {

    private final List<String> unavailableItems;

    public StockUnavailableException(List<String> unavailableItems) {
        super("One or more items are unavailable: " + unavailableItems);
        this.unavailableItems = unavailableItems;
    }

    public List<String> getUnavailableItems() {
        return unavailableItems;
    }
}
