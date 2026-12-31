package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CouponCheckRequest(@NotNull @Size(max = 50) String code,
                                 @NotEmpty @Size(max = 100) List<@NotNull @Valid CartItemRequest> items) {
}
