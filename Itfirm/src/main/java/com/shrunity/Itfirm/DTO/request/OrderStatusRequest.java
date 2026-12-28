package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.constraints.NotBlank;

public record OrderStatusRequest(@NotBlank(message = "Choose a status.") String status) {
}
