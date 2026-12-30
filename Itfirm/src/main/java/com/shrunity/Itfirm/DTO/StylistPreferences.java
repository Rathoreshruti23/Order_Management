package com.shrunity.Itfirm.DTO;

/** What a shopper told Luna so far. Null for what they didn't say. */
public record StylistPreferences(String occasion, Integer budget, String size, String style) {
}
