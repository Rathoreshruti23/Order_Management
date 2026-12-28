package com.shrunity.Itfirm.DTO.response;

import java.util.List;

public record CartResponse(List<Item> items) {

    /** price is what the customer pays for one piece; mrp is the price before the discount;
     * available is how many are in stock, or null if that isn't tracked. */
    public record Item(Long productId, String name, String image, int price, int mrp,
                       String size, String color, int quantity, Integer available) {
    }
}
