package com.wickedgoth.shopstream.product;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {
    private final ProductRepository products;
    private final ProcessedOrderRepository processedOrders;
    private final KafkaTemplate<String, Object> kafka;
    private final KafkaTopics topics;

    public ProductService(ProductRepository products, ProcessedOrderRepository processedOrders,
                          KafkaTemplate<String, Object> kafka, KafkaTopics topics) {
        this.products = products;
        this.processedOrders = processedOrders;
        this.kafka = kafka;
        this.topics = topics;
    }

    public List<Product> list() { return products.findAll(); }

    @Cacheable(value = "products", key = "#id")
    public Product get(long id) {
        return products.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    @CacheEvict(value = "products", allEntries = true)
    public Product create(ProductRequest request) {
        Product saved = products.save(new Product(request.name(), request.description(), request.category(),
                request.price(), request.stock()));
        publishProductEvent("ProductCreated", saved);
        return saved;
    }

    @CacheEvict(value = "products", allEntries = true)
    public Product update(long id, ProductRequest request) {
        Product product = products.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
        product.setName(request.name());
        product.setDescription(request.description());
        product.setCategory(request.category());
        product.setPrice(request.price());
        product.setStock(request.stock());
        Product saved = products.save(product);
        publishProductEvent("ProductUpdated", saved);
        return saved;
    }

    @CacheEvict(value = "products", allEntries = true)
    public void delete(long id) {
        Product product = products.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
        products.delete(product);
        Map<String, Object> event = new HashMap<>();
        event.put("eventType", "ProductDeleted");
        event.put("productId", id);
        kafka.send(topics.productEvents(), String.valueOf(id), event);
    }

    @Transactional
    @CacheEvict(value = "products", allEntries = true)
    public void reserveStock(String orderId, JsonNode items) {
        Optional<ProcessedOrder> previous = processedOrders.findById(orderId);
        if (previous.isPresent()) {
            publishInventoryResult(previous.get());
            return;
        }

        Map<Long, Integer> quantities = new HashMap<>();
        for (JsonNode item : items) {
            long id = item.path("productId").asLong();
            int quantity = item.path("quantity").asInt();
            quantities.merge(id, quantity, Integer::sum);
        }

        List<Long> ids = new ArrayList<>(quantities.keySet());
        ids.sort(Comparator.naturalOrder());
        List<Product> found = ids.isEmpty() ? List.of() : products.findAllForUpdate(ids);
        Map<Long, Product> byId = new HashMap<>();
        found.forEach(product -> byId.put(product.getId(), product));

        String reason = null;
        for (Long id : ids) {
            Product product = byId.get(id);
            if (product == null) {
                reason = "Product " + id + " does not exist";
                break;
            }
            if (product.getStock() < quantities.get(id)) {
                reason = "Not enough stock for " + product.getName();
                break;
            }
        }

        String result = reason == null ? "StockReserved" : "StockRejected";
        if (reason == null) {
            for (Long id : ids) {
                Product product = byId.get(id);
                product.setStock(product.getStock() - quantities.get(id));
                products.save(product);
                publishProductEvent("ProductUpdated", product);
            }
        }

        ProcessedOrder processed = processedOrders.save(new ProcessedOrder(orderId, result, reason));
        publishInventoryResult(processed);
    }

    private void publishInventoryResult(ProcessedOrder processed) {
        Map<String, Object> event = new HashMap<>();
        event.put("eventType", processed.getResult());
        event.put("orderId", processed.getOrderId());
        event.put("reason", processed.getReason());
        kafka.send(topics.inventoryEvents(), processed.getOrderId(), event);
    }

    private void publishProductEvent(String eventType, Product product) {
        Map<String, Object> event = new HashMap<>();
        event.put("eventType", eventType);
        event.put("productId", product.getId());
        event.put("name", product.getName());
        event.put("description", product.getDescription());
        event.put("category", product.getCategory());
        event.put("price", product.getPrice());
        event.put("stock", product.getStock());
        kafka.send(topics.productEvents(), String.valueOf(product.getId()), event);
    }

    public static class ProductNotFoundException extends RuntimeException {
        public ProductNotFoundException(long id) { super("Product " + id + " was not found"); }
    }
}
