package com.wickedgoth.shopstream.cart;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "order-service")
public interface OrderClient {
    @PostMapping("/orders")
    CartService.OrderAccepted placeOrder(@RequestBody CartService.OrderRequest request);
}
