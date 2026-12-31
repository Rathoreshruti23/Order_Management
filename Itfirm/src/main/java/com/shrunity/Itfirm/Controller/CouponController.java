package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.CouponActiveRequest;
import com.shrunity.Itfirm.DTO.request.CouponCheckRequest;
import com.shrunity.Itfirm.DTO.request.CouponRequest;
import com.shrunity.Itfirm.DTO.response.CouponCheckResponse;
import com.shrunity.Itfirm.DTO.response.CouponResponse;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.CouponService;
import com.shrunity.Itfirm.Service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** SecurityConfig asks for an account, and for an admin on /api/admin/**. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;
    private final OrderService orderService;
    private final UserRepository userRepository;

    /** Before ordering: what a code would take off. */
    @PostMapping("/coupons/check")
    public CouponCheckResponse check(Authentication authentication, @Valid @RequestBody CouponCheckRequest request) {
        return orderService.checkCoupon(userRepository.findByEmail(authentication.getName()).orElseThrow(), request);
    }

    @GetMapping("/admin/coupons")
    public List<CouponResponse> list() {
        return couponService.list();
    }

    @PostMapping("/admin/coupons")
    @ResponseStatus(HttpStatus.CREATED)
    public CouponResponse create(@RequestBody CouponRequest request) {
        return couponService.create(request);
    }

    @PutMapping("/admin/coupons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setActive(@PathVariable Long id, @Valid @RequestBody CouponActiveRequest request) {
        couponService.setActive(id, request.active());
    }

    @DeleteMapping("/admin/coupons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        couponService.delete(id);
    }
}
