package com.wickedgoth.shopstream.order;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class InventoryListener {
    private final OrderService orders;

    public InventoryListener(OrderService orders) { this.orders = orders; }

    @KafkaListener(topics = "${shopstream.kafka.topics.inventory-events}", groupId = "order-service")
    public void receive(JsonNode event) { orders.applyInventoryResult(event); }
}
