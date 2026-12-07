package com.wickedgoth.shopstream.order;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "product-service", configuration = RequestIdFeignConfig.class)
public interface ProductClient {
    @GetMapping("/products/{id}")
    OrderService.ProductInfo getProduct(@PathVariable("id") Long id);
}
