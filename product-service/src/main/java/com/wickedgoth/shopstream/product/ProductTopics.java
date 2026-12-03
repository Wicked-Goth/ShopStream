package com.wickedgoth.shopstream.product;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class ProductTopics {
    private final KafkaTopics topics;

    public ProductTopics(KafkaTopics topics) { this.topics = topics; }

    @Bean
    NewTopic orderEvents() {
        return TopicBuilder.name(topics.orderEvents()).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic inventoryEvents() {
        return TopicBuilder.name(topics.inventoryEvents()).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic productEvents() {
        return TopicBuilder.name(topics.productEvents()).partitions(3).replicas(1).build();
    }
}
