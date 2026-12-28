package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.CartRequest;
import com.shrunity.Itfirm.DTO.response.CartResponse;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.CartService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own cart. */
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final UserRepository userRepository;

    @GetMapping
    public CartResponse get(Authentication authentication) {
        return cartService.get(userId(authentication));
    }

    @PutMapping
    public CartResponse save(Authentication authentication, @Valid @RequestBody CartRequest request) {
        Long userId = userId(authentication);
        cartService.save(userId, request.items());
        return cartService.get(userId);
    }

    private Long userId(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName()).orElseThrow().getId();
    }
}
