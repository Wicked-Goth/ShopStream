package com.wickedgoth.shopstream.product;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class KafkaTopics {
    private final String orderEvents;
    private final String inventoryEvents;
    private final String productEvents;

    public KafkaTopics(
            @Value("${shopstream.kafka.topics.order-events}") String orderEvents,
            @Value("${shopstream.kafka.topics.inventory-events}") String inventoryEvents,
            @Value("${shopstream.kafka.topics.product-events}") String productEvents) {
        this.orderEvents = orderEvents;
        this.inventoryEvents = inventoryEvents;
        this.productEvents = productEvents;
    }

    public String orderEvents() { return orderEvents; }
    public String inventoryEvents() { return inventoryEvents; }
    public String productEvents() { return productEvents; }
}
