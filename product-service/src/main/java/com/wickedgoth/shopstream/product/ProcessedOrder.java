package com.wickedgoth.shopstream.product;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "processed_orders")
public class ProcessedOrder {
    @Id
    private String orderId;
    private String result;
    private String reason;

    protected ProcessedOrder() { }

    public ProcessedOrder(String orderId, String result, String reason) {
        this.orderId = orderId;
        this.result = result;
        this.reason = reason;
    }

    public String getOrderId() { return orderId; }
    public String getResult() { return result; }
    public String getReason() { return reason; }
}
