package com.wickedgoth.shopstream.cart;

import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.TimeToLive;

@RedisHash("carts")
public class Cart {
    @Id
    private String userId;
    private List<CartLine> items = new ArrayList<>();
    private Long expiresInSeconds = 604800L;

    public Cart() { }

    public Cart(String userId) { this.userId = userId; }

    public String getUserId() { return userId; }
    public List<CartLine> getItems() { return items; }
    public void setItems(List<CartLine> items) { this.items = items; }
    @TimeToLive
    public Long getExpiresInSeconds() { return expiresInSeconds; }
    public void setExpiresInSeconds(Long expiresInSeconds) { this.expiresInSeconds = expiresInSeconds; }
}
