package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.ReviewRequest;
import com.shrunity.Itfirm.DTO.request.ReviewVisibilityRequest;
import com.shrunity.Itfirm.DTO.response.MyReviewResponse;
import com.shrunity.Itfirm.DTO.response.PageResponse;
import com.shrunity.Itfirm.DTO.response.ReviewResponse;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.ReviewService;
import com.shrunity.Itfirm.entity.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Anyone can read reviews. SecurityConfig asks for an account on /mine, and for an admin on /api/admin/**. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;
    private final UserRepository userRepository;

    @GetMapping("/products/{productId}/reviews")
    public PageResponse<ReviewResponse> list(@PathVariable Long productId, @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "5") int size) {
        return reviewService.list(productId, page, size);
    }

    @GetMapping("/reviews/latest")
    public List<ReviewResponse> latest() {
        return reviewService.latest();
    }

    @GetMapping("/products/{productId}/reviews/mine")
    public MyReviewResponse mine(Authentication authentication, @PathVariable Long productId) {
        return reviewService.mine(currentUser(authentication), productId);
    }

    @PutMapping("/products/{productId}/reviews/mine")
    public MyReviewResponse save(Authentication authentication, @PathVariable Long productId,
                                 @Valid @RequestBody ReviewRequest request) {
        return reviewService.save(currentUser(authentication), productId, request);
    }

    @DeleteMapping("/products/{productId}/reviews/mine")
    public MyReviewResponse delete(Authentication authentication, @PathVariable Long productId) {
        return reviewService.delete(currentUser(authentication), productId);
    }

    @GetMapping("/admin/reviews")
    public PageResponse<ReviewResponse> listAll(@RequestParam(required = false) Boolean hidden,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return reviewService.listAll(hidden, page, size);
    }

    @PutMapping("/admin/products/{productId}/reviews/{reviewId}")
    public ReviewResponse setHidden(@PathVariable Long productId, @PathVariable Long reviewId,
                                    @Valid @RequestBody ReviewVisibilityRequest request) {
        return reviewService.setHidden(productId, reviewId, request.hidden());
    }

    private User currentUser(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName()).orElseThrow();
    }
}
