package com.shrunity.Itfirm.DTO.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** note is for declining. restock says whether received items can be sold again. upiId is where a refund was sent. */
public record ReturnStatusRequest(@NotBlank(message = "Choose a status.") String status,
                                  @Size(max = 500, message = "Use at most 500 characters.") String note,
                                  boolean restock, String upiId) {
}
