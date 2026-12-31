package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.Review;
import com.shrunity.Itfirm.entity.User;

import java.time.Instant;

/** customerEmail is only filled in for admins. */
public record ReviewResponse(Long id, Long productId, String productName, int rating, String text, String name,
                             Instant createdAt, boolean hidden, String customerEmail) {

    public static ReviewResponse from(Review r) {
        return from(r, null);
    }

    public static ReviewResponse forAdmin(Review r) {
        return from(r, r.getUser().getEmail());
    }

    private static ReviewResponse from(Review r, String email) {
        return new ReviewResponse(r.getId(), r.getProduct().getId(), r.getProduct().getProductName(), r.getRating(),
                r.getText(), publicName(r.getUser()), r.getCreatedAt(), r.isHidden(), email);
    }

    /** "Asha Rao" becomes "Asha R.": everyone can read reviews. */
    private static String publicName(User user) {
        String name = user.getFullName() == null ? "" : user.getFullName().strip();
        if (name.isEmpty() || name.contains("@")) {
            return "Customer";
        }
        String[] parts = name.split("\\s+");
        String last = parts[parts.length - 1];
        return parts.length == 1 ? last : parts[0] + " " + last.substring(0, last.offsetByCodePoints(0, 1)) + ".";
    }
}
