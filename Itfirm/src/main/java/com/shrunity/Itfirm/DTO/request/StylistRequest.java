package com.shrunity.Itfirm.DTO.request;

import com.shrunity.Itfirm.DTO.StylistPreferences;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** history is the chat so far, with or without the new message at the end. */
public record StylistRequest(@NotBlank @Size(max = 500) String message, StylistPreferences preferences,
                             List<Turn> history) {

    /** role is user or assistant. */
    public record Turn(String role, String content) {
    }
}
