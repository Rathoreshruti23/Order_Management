package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** One line of a cart or an order. It has no price: prices always come from our own catalogue. */
public record CartItemRequest(
        @NotNull Long productId,
        @NotBlank @Size(max = 100) String size,
        @NotBlank @Size(max = 100) String color,
        @Min(1) @Max(10) int quantity) {
}
