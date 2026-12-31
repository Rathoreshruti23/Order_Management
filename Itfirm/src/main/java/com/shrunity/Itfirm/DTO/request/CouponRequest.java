package com.shrunity.Itfirm.DTO.request;

import java.time.LocalDate;

/** Either percent or amount. The rest is optional. CouponService checks it, see Coupon for what the fields mean. */
public record CouponRequest(String code, Integer percent, Integer amount, Integer maxDiscount, Integer minOrder,
                            LocalDate lastDay, Integer maxUses) {
}
