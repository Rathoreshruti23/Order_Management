package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.Coupon;

import java.time.LocalDate;

/**
 * For admins.
 *
 * @param uses      orders that used it, without cancelled ones
 * @param deletable whether no order ever used it
 */
public record CouponResponse(Long id, String code, Integer percent, Integer amount, Integer maxDiscount, int minOrder,
                             LocalDate lastDay, Integer maxUses, boolean active, boolean expired, long uses,
                             boolean deletable) {

    public static CouponResponse from(Coupon c, long uses, boolean deletable) {
        return new CouponResponse(c.getId(), c.getCode(), c.getPercent(), c.getAmount(), c.getMaxDiscount(),
                c.getMinOrder(), c.getLastDay(), c.getMaxUses(), c.isActive(), c.isExpired(), uses, deletable);
    }
}
