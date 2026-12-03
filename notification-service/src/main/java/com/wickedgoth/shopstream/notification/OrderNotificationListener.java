package com.wickedgoth.shopstream.notification;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderNotificationListener {
    private static final Logger log = LoggerFactory.getLogger(OrderNotificationListener.class);

    @KafkaListener(topics = {"${shopstream.kafka.topics.order-events}", "${shopstream.kafka.topics.inventory-events}"},
            groupId = "notification-service")
    public void receive(JsonNode event) {
        String type = event.path("eventType").asText();
        if ("OrderConfirmed".equals(type) || "OrderRejected".equals(type)) {
            log.info("Email notification: order {} is {}", event.path("orderId").asText(),
                    "OrderConfirmed".equals(type) ? "confirmed" : "rejected");
        }
    }
}
