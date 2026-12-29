package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** upiId is needed only for an order that was paid in cash. */
public record ReturnRequest(
        @NotEmpty(message = "Choose what you want to return.") @Size(max = 100) List<@NotNull @Valid Line> items,
        // Keep in step with shrunity-store/src/components/ReturnForm.jsx
        @NotNull(message = "Choose a reason.")
        @Pattern(regexp = "Doesn't fit|Not as described|Damaged or faulty|Wrong item|Changed my mind", message = "Choose a reason.")
        String reason,
        @Size(max = 500, message = "Use at most 500 characters.") String details,
        String upiId) {

    /** line is the position in the order's list of items, from 0. */
    public record Line(@NotNull @Min(0) Integer line, @NotNull @Min(1) Integer quantity) {
    }
}
