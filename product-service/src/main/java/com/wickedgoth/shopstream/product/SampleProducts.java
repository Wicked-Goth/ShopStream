package com.wickedgoth.shopstream.product;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class SampleProducts implements CommandLineRunner {
    private final ProductRepository repository;
    private final ProductService service;
    private final boolean shouldSeed;

    public SampleProducts(ProductRepository repository, ProductService service,
                          @Value("${shopstream.seed-samples:true}") boolean shouldSeed) {
        this.repository = repository;
        this.service = service;
        this.shouldSeed = shouldSeed;
    }

    @Override
    public void run(String... args) {
        if (!shouldSeed || repository.count() > 0) return;

        List<ProductRequest> demoProducts = List.of(
                new ProductRequest("AK-47 | Redline", "Classic red and black rifle finish", "Rifles", new BigDecimal("28.50"), 14),
                new ProductRequest("AWP | Asiimov", "White, orange and black sniper rifle finish", "Sniper Rifles", new BigDecimal("96.00"), 5),
                new ProductRequest("M4A1-S | Printstream", "Pearl white rifle finish with neon details", "Rifles", new BigDecimal("84.25"), 7),
                new ProductRequest("Desert Eagle | Blaze", "Gold flame pistol finish", "Pistols", new BigDecimal("155.00"), 3),
                new ProductRequest("USP-S | Kill Confirmed", "Colourful silenced pistol finish", "Pistols", new BigDecimal("61.75"), 9),
                new ProductRequest("Karambit | Doppler", "Curved knife with a glossy Doppler pattern", "Knives", new BigDecimal("420.00"), 2),
                new ProductRequest("Butterfly Knife | Marble Fade", "Flip knife with a bright marble pattern", "Knives", new BigDecimal("385.50"), 2),
                new ProductRequest("Glock-18 | Vogue", "Pink and purple art style pistol finish", "Pistols", new BigDecimal("9.90"), 22));

        demoProducts.forEach(service::create);
    }
}
