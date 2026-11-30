package com.wickedgoth.shopstream.cart;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public final class CartRequests {
    private CartRequests() { }
    public record AddItem(@NotNull @Positive Long productId, @NotNull @Positive Integer quantity) { }
    public record ChangeQuantity(@NotNull @Positive Integer quantity) { }
}
