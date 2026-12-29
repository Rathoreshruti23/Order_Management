package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;

/** confirmEmail is true while the storefront should ask the customer to confirm their address. */
public record UserResponse(Long id, String fullName, String email, boolean admin, boolean confirmEmail) {

    public static UserResponse from(User user, boolean confirmEmail) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getRole() == Role.ROLE_ADMIN, confirmEmail);
    }
}
