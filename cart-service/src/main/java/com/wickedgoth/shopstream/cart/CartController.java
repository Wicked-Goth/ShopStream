package com.wickedgoth.shopstream.cart;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/carts/{userId}")
public class CartController {
    private final CartService carts;

    public CartController(CartService carts) { this.carts = carts; }

    @GetMapping
    public Cart get(@PathVariable String userId) { return carts.get(userId); }

    @PostMapping("/items")
    public Cart add(@PathVariable String userId, @Valid @RequestBody CartRequests.AddItem request) {
        return carts.add(userId, request);
    }

    @PutMapping("/items/{productId}")
    public Cart changeQuantity(@PathVariable String userId, @PathVariable long productId,
                               @Valid @RequestBody CartRequests.ChangeQuantity request) {
        return carts.changeQuantity(userId, productId, request);
    }

    @DeleteMapping("/items/{productId}")
    public Cart removeItem(@PathVariable String userId, @PathVariable long productId) {
        return carts.removeItem(userId, productId);
    }

    @DeleteMapping
    public ResponseEntity<Void> empty(@PathVariable String userId) {
        carts.empty(userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/checkout")
    public ResponseEntity<CartService.OrderAccepted> checkout(@PathVariable String userId) {
        return ResponseEntity.accepted().body(carts.checkout(userId));
    }
}
