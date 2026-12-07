package com.wickedgoth.shopstream.cart;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "product-service", configuration = RequestIdFeignConfig.class)
public interface ProductClient {
    @GetMapping("/products/{id}")
    CartService.ProductInfo getProduct(@PathVariable("id") Long id);
}
