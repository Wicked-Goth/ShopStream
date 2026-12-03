package com.wickedgoth.shopstream.search;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ProductEventListener {
    private final ProductSearchRepository products;

    public ProductEventListener(ProductSearchRepository products) { this.products = products; }

    @KafkaListener(topics = "${shopstream.kafka.topics.product-events}", groupId = "search-service")
    public void receive(JsonNode event) {
        long id = event.path("productId").asLong();
        String eventType = event.path("eventType").asText();
        if ("ProductDeleted".equals(eventType)) {
            products.deleteById(id);
            return;
        }

        if ("ProductCreated".equals(eventType) || "ProductUpdated".equals(eventType)) {
            ProductDocument product = new ProductDocument(id,
                    event.path("name").asText(),
                    event.path("description").asText(),
                    event.path("category").asText(),
                    event.path("price").asDouble(),
                    event.path("stock").asInt());
            products.save(product);
        }
    }
}
