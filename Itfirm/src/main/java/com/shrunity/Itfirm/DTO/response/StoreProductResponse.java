package com.shrunity.Itfirm.DTO.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.ProductColor;

import java.util.List;

/** A product in the shape the React storefront expects. */
public record StoreProductResponse(
        Long id,
        String name,
        String category,
        int price,
        int salePrice,
        double rating,
        int reviewCount,
        List<String> sizes,
        List<ProductColor> colors,
        String image,
        String description,
        List<String> tags,
        boolean trending,
        @JsonProperty("isNew") boolean isNew,
        List<StockLevel> stock) { // null when stock isn't tracked

    public static StoreProductResponse from(Product p, List<StockLevel> stock) {
        return new StoreProductResponse(
                p.getId(),
                p.getProductName(),
                p.getCategory(),
                p.getPrice(),
                p.getSellingPrice(),
                p.getRating() != null ? p.getRating() : 0,
                p.getReviewCount() != null ? p.getReviewCount() : 0,
                p.getSizes() != null ? p.getSizes() : List.of(),
                p.getColors() != null ? p.getColors() : List.of(),
                p.getImage(),
                p.getDescription(),
                List.copyOf(p.getTags()),
                Boolean.TRUE.equals(p.getTrending()),
                Boolean.TRUE.equals(p.getNewArrival()),
                stock);
    }
}
