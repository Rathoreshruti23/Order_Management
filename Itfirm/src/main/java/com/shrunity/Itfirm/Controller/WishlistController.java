package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.WishlistRequest;
import com.shrunity.Itfirm.Service.WishlistService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The signed-in user's own wishlist: product IDs, oldest first. */
@RestController
@RequestMapping("/api/wishlist")
@RequiredArgsConstructor
public class WishlistController {

    private final WishlistService wishlistService;

    @GetMapping
    public List<Long> get(Authentication authentication) {
        return wishlistService.get(authentication.getName());
    }

    @PostMapping
    public List<Long> add(Authentication authentication, @Valid @RequestBody WishlistRequest request) {
        return wishlistService.add(authentication.getName(), request.productIds());
    }

    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(Authentication authentication, @PathVariable Long productId) {
        wishlistService.remove(authentication.getName(), productId);
    }
}
