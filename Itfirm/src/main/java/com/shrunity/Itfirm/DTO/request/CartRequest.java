package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CartRequest(@NotNull @Size(max = 100) List<@NotNull @Valid CartItemRequest> items) {
}
