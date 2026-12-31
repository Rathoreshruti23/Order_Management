package com.shrunity.Itfirm.DTO.response;

/**
 * @param allowed     whether the customer received the product, and so can review it
 * @param review      theirs, or null
 * @param rating      the product's average
 * @param reviewCount how many reviews that is the average of
 */
public record MyReviewResponse(boolean allowed, ReviewResponse review, double rating, int reviewCount) {
}
