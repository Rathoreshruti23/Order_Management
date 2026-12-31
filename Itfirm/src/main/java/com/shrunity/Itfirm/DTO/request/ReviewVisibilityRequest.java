package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.constraints.NotNull;

public record ReviewVisibilityRequest(@NotNull Boolean hidden) {
}
