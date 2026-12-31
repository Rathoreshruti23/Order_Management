package com.shrunity.Itfirm.DTO.request;

import com.shrunity.Itfirm.entity.ShippingAddress;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OrderRequest(
        @NotEmpty(message = "Your cart is empty.") @Size(max = 100) List<@NotNull @Valid CartItemRequest> items,
        @NotNull(message = "Enter a delivery address.") @Valid ShippingAddress shippingAddress,
        @NotNull @Pattern(regexp = "COD|ONLINE", message = "Pay by cash on delivery (COD) or ONLINE.") String paymentMethod,
        @Size(max = 50) String couponCode) { // may be left out
}
