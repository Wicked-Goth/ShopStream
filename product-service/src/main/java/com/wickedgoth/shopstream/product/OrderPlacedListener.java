package com.wickedgoth.shopstream.product;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderPlacedListener {
    private final ProductService products;

    public OrderPlacedListener(ProductService products) { this.products = products; }

    @KafkaListener(topics = "${shopstream.kafka.topics.order-events}", groupId = "product-service")
    public void receive(JsonNode event) {
        if ("OrderPlaced".equals(event.path("eventType").asText())) {
            products.reserveStock(event.path("orderId").asText(), event.path("items"));
        }
    }
}
