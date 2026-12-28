package com.shrunity.Itfirm.DTO.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** What an admin fills in for a storefront product. Ratings aren't included: they come from customers. */
public record StoreProductRequest(
        @NotBlank(message = "Enter a product name.")
        @Size(max = 100, message = "Use at most 100 characters.")
        String name,

        // The categories in shrunity-store/src/data/categories.js ("new-arrivals" is isNew instead)
        @NotNull(message = "Choose a category.")
        @Pattern(regexp = "dresses|tops|jeans|ethnic-wear|accessories", message = "Choose a category.")
        String category,

        @NotNull(message = "Enter a price.")
        @Min(value = 1, message = "The price must be between 1 and 100000.")
        @Max(value = 100000, message = "The price must be between 1 and 100000.")
        Integer price,

        @Min(value = 1, message = "The sale price must be at least 1.")
        Integer salePrice,

        @NotEmpty(message = "Choose at least one size.")
        List<@NotNull @Pattern(regexp = "XS|S|M|L|XL", message = "Sizes must be XS, S, M, L or XL.") String> sizes,

        @NotEmpty(message = "Add at least one colour.")
        @Size(max = 20, message = "Use at most 20 colours.")
        List<@NotNull @Valid Color> colors,

        @NotBlank(message = "Add a photo.")
        @Size(max = 255, message = "Use at most 255 characters.")
        // A web address, or an uploaded photo (see ImageController)
        @Pattern(regexp = "https?://\\S+|/images/[0-9a-f]{32}",
                message = "Upload a photo, or enter an image address that starts with https://.")
        String image,

        @NotBlank(message = "Enter a description.")
        @Size(max = 1000, message = "Use at most 1000 characters.")
        String description,

        @Size(max = 20, message = "Use at most 20 tags.")
        List<@NotBlank @Size(max = 50) String> tags,

        boolean trending,

        @JsonProperty("isNew") boolean isNew,

        // Leave out to keep the stock as it is
        @Size(max = 100)
        List<@NotNull @Valid Stock> stock) {

    /**
     * Pieces of one size and colour. previous is the number the admin was shown; if orders have changed it
     * since, the update is refused instead of overwriting the change.
     */
    public record Stock(
            @NotBlank String size,
            @NotBlank String color,
            @NotNull(message = "Enter the stock.")
            @Min(value = 0, message = "Stock can't be negative.")
            @Max(value = 100000, message = "Stock can be at most 100000.")
            Integer quantity,
            Integer previous) {
    }

    public record Color(
            @NotBlank(message = "Enter a colour name.") @Size(max = 50) String name,
            @NotNull @Pattern(regexp = "#[0-9A-Fa-f]{6}", message = "Use a colour like #E4829A.") String hex) {
    }
}
