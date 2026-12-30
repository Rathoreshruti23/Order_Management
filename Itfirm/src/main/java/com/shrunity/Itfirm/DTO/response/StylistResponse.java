package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.DTO.StylistPreferences;

import java.util.List;

public record StylistResponse(String reply, List<StoreProductResponse> products, StylistPreferences preferences) {
}
