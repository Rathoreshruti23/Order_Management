package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** text may be left out. */
public record ReviewRequest(
        @NotNull(message = "Choose 1 to 5 stars.") @Min(value = 1, message = "Choose 1 to 5 stars.")
        @Max(value = 5, message = "Choose 1 to 5 stars.") Integer rating,
        @Size(max = 1000, message = "Use at most 1000 characters.") String text) {
}
