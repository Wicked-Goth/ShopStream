package com.wickedgoth.shopstream.order;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final KafkaTemplate<String, Object> kafka;
    private final RestClient productClient;

    public OrderService(OrderRepository orders, KafkaTemplate<String, Object> kafka, RestClient.Builder builder,
                        @Value("${services.product.url}") String productUrl) {
        this.orders = orders;
        this.kafka = kafka;
        this.productClient = builder.baseUrl(productUrl).build();
    }

    public OrderEntity place(OrderRequest request) {
        String id = UUID.randomUUID().toString();
        OrderEntity order = new OrderEntity(id, OrderStatus.PENDING, BigDecimal.ZERO, Instant.now());
        BigDecimal total = BigDecimal.ZERO;
        List<Map<String, Object>> eventItems = new ArrayList<>();

        for (OrderRequest.Item item : request.items()) {
            ProductInfo product = productClient.get().uri("/products/{id}", item.productId())
                    .retrieve().body(ProductInfo.class);
            if (product == null) throw new IllegalArgumentException("Product " + item.productId() + " was not found");
            order.addItem(new OrderItem(product.id(), item.quantity(), product.price()));
            total = total.add(product.price().multiply(BigDecimal.valueOf(item.quantity())));
            eventItems.add(Map.of("productId", item.productId(), "quantity", item.quantity()));
        }

        order.setTotal(total);
        orders.save(order);
        Map<String, Object> event = new HashMap<>();
        event.put("eventType", "OrderPlaced");
        event.put("orderId", id);
        event.put("items", eventItems);
        kafka.send("order-events", id, event);
        return order;
    }

    public OrderEntity find(String id) {
        return orders.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    @org.springframework.transaction.annotation.Transactional
    public void applyInventoryResult(JsonNode event) {
        String id = event.path("orderId").asText();
        OrderEntity order = orders.findById(id).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.PENDING) return;

        boolean reserved = "StockReserved".equals(event.path("eventType").asText());
        order.setStatus(reserved ? OrderStatus.CONFIRMED : OrderStatus.REJECTED);
        String reason = event.path("reason").asText(null);
        order.setRejectionReason(reason);
        orders.save(order);

        Map<String, Object> statusEvent = new HashMap<>();
        statusEvent.put("eventType", reserved ? "OrderConfirmed" : "OrderRejected");
        statusEvent.put("orderId", id);
        statusEvent.put("status", order.getStatus().name());
        statusEvent.put("reason", reason);
        kafka.send("order-events", id, statusEvent);
    }

    public static class OrderNotFoundException extends RuntimeException {
        public OrderNotFoundException(String id) { super("Order " + id + " was not found"); }
    }

    public record ProductInfo(Long id, String name, String description, String category,
                              BigDecimal price, Integer stock) { }
}
