package com.wickedgoth.shopstream.cart;

import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class CartService {
    private final CartRepository carts;
    private final RestClient productClient;
    private final RestClient orderClient;

    public CartService(CartRepository carts, RestClient.Builder builder,
                       @Value("${services.product.url}") String productUrl,
                       @Value("${services.order.url}") String orderUrl) {
        this.carts = carts;
        this.productClient = builder.baseUrl(productUrl).build();
        this.orderClient = builder.baseUrl(orderUrl).build();
    }

    public Cart get(String userId) {
        return carts.findById(userId).orElseGet(() -> new Cart(userId));
    }

    public Cart add(String userId, CartRequests.AddItem request) {
        productClient.get().uri("/products/{id}", request.productId()).retrieve().toBodilessEntity();
        Cart cart = get(userId);
        CartLine existing = cart.getItems().stream()
                .filter(line -> line.getProductId().equals(request.productId()))
                .findFirst().orElse(null);
        if (existing == null) cart.getItems().add(new CartLine(request.productId(), request.quantity()));
        else existing.setQuantity(existing.getQuantity() + request.quantity());
        return carts.save(cart);
    }

    public Cart changeQuantity(String userId, long productId, CartRequests.ChangeQuantity request) {
        Cart cart = get(userId);
        CartLine line = findLine(cart, productId);
        line.setQuantity(request.quantity());
        return carts.save(cart);
    }

    public Cart removeItem(String userId, long productId) {
        Cart cart = get(userId);
        cart.getItems().removeIf(line -> line.getProductId().equals(productId));
        return carts.save(cart);
    }

    public void empty(String userId) { carts.deleteById(userId); }

    public OrderAccepted checkout(String userId) {
        Cart cart = get(userId);
        if (cart.getItems().isEmpty()) throw new IllegalArgumentException("The cart is empty");

        OrderRequest request = new OrderRequest(cart.getItems().stream()
                .map(line -> new OrderRequest.Item(line.getProductId(), line.getQuantity()))
                .toList());
        OrderAccepted accepted = orderClient.post().uri("/orders").body(request).retrieve().body(OrderAccepted.class);
        if (accepted == null) throw new IllegalStateException("The order service did not return an order");
        carts.deleteById(userId);
        return accepted;
    }

    private CartLine findLine(Cart cart, long productId) {
        return cart.getItems().stream().filter(line -> line.getProductId().equals(productId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("That item is not in the cart"));
    }

    public record OrderRequest(java.util.List<Item> items) {
        public record Item(Long productId, Integer quantity) { }
    }

    public record OrderAccepted(String id, String status, java.math.BigDecimal total) { }
}
