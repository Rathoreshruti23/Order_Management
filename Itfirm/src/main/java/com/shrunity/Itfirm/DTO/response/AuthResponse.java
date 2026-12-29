package com.shrunity.Itfirm.DTO.response;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
@Getter
@Setter
@AllArgsConstructor
public class AuthResponse {
    private String token;
    private UserResponse user;
    /** Whether signing in with Google made an earlier password stop working. */
    private boolean passwordRemoved;
}
