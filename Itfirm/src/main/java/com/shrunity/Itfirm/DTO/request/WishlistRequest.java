package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record WishlistRequest(@NotNull @Size(max = 500) List<@NotNull Long> productIds) {
}
