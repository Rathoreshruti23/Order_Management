package com.shrunity.Itfirm.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.ZoneId;

/** A code that takes money off an order, once per customer. Which orders used it is in CustomerOrder.couponCode. */
@Entity
@Table(name = "coupons")
@Getter
@Setter
public class Coupon {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** In capitals. */
    @Column(nullable = false, unique = true, length = 20)
    private String code;

    /** Either this or amount is set. */
    private Integer percent;

    /** In rupees, like all the amounts here. */
    private Integer amount;

    /** The most a percentage can take off, or null. */
    private Integer maxDiscount;

    /** What the items have to cost, without shipping. */
    @Column(nullable = false)
    private int minOrder;

    /** The last day it works, in India, or null. */
    private LocalDate lastDay;

    /** How many orders can use it in total, or null. */
    private Integer maxUses;

    /** Whether an admin has it switched on. */
    @Column(nullable = false)
    private boolean active = true;

    public boolean isExpired() {
        return lastDay != null && LocalDate.now(INDIA).isAfter(lastDay);
    }

    /** Always less than the subtotal, so there is something left to pay. */
    public int discountOn(int subtotal) {
        if (amount != null) {
            return Math.min(amount, subtotal - 1);
        }
        int discount = (int) ((long) subtotal * percent / 100);
        return maxDiscount == null ? discount : Math.min(discount, maxDiscount);
    }
}
