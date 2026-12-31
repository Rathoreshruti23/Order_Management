package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.CouponRequest;
import com.shrunity.Itfirm.DTO.response.CouponResponse;
import com.shrunity.Itfirm.Repository.CouponRepository;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.OrderRepository.CouponUse;
import com.shrunity.Itfirm.entity.Coupon;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidCouponException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Coupons can't be edited, so that customers get what they were promised: switch one off and make another. */
@Service
@RequiredArgsConstructor
@Transactional
public class CouponService {

    private static final int MOST = 1_000_000;

    private final CouponRepository couponRepository;
    private final OrderRepository orderRepository;

    /**
     * The coupon this customer typed, locked if it is for an order. Call it before anything else is read in the
     * transaction: MySQL would otherwise count the uses as they were before we had the lock.
     */
    Coupon find(User user, String typed, boolean forOrder) {
        String code = normalized(typed);
        Coupon coupon = (forOrder ? couponRepository.findByCodeForUpdate(code) : couponRepository.findByCode(code))
                .filter(Coupon::isActive)
                .orElseThrow(() -> new InvalidCouponException("That coupon code isn't valid."));
        if (coupon.isExpired()) {
            throw new InvalidCouponException("This coupon has expired.");
        }
        if (orderRepository.existsByUserIdAndCouponCodeAndStatusNot(user.getId(), code, OrderStatus.CANCELLED)) {
            throw new InvalidCouponException("You've already used this coupon. It works once per customer.");
        }
        if (coupon.getMaxUses() != null
                && orderRepository.countByCouponCodeAndStatusNot(code, OrderStatus.CANCELLED) >= coupon.getMaxUses()) {
            throw new InvalidCouponException("This coupon has been used up.");
        }
        return coupon;
    }

    /** What it takes off items that cost this much together. */
    static int discount(Coupon coupon, int subtotal) {
        if (subtotal < coupon.getMinOrder()) {
            throw new InvalidCouponException("This coupon is for orders of " + OrderEmails.rupees(coupon.getMinOrder())
                    + " or more. Add " + OrderEmails.rupees(coupon.getMinOrder() - subtotal) + " to use it.");
        }
        return coupon.discountOn(subtotal);
    }

    private static String normalized(String code) {
        return code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
    }

    /** Newest first. For admins, like everything below. */
    @Transactional(readOnly = true)
    public List<CouponResponse> list() {
        Map<String, CouponUse> uses = orderRepository.countCouponUses(OrderStatus.CANCELLED).stream()
                .collect(Collectors.toMap(CouponUse::code, Function.identity()));
        return couponRepository.findAllByOrderByIdDesc().stream().map(c -> {
            CouponUse use = uses.get(c.getCode());
            return CouponResponse.from(c, use == null ? 0 : use.counted(), use == null);
        }).toList();
    }

    public CouponResponse create(CouponRequest r) {
        Coupon coupon = new Coupon();
        coupon.setCode(normalized(r.code()));
        require(coupon.getCode().matches("[A-Z0-9]{3,20}"), "Use 3 to 20 letters and numbers for the code, without spaces.");
        require((r.percent() == null) != (r.amount() == null), "Choose either a percentage or an amount.");
        require(r.percent() == null || (r.percent() >= 1 && r.percent() <= 90), "The percentage has to be from 1 to 90.");
        checkAmount(r.amount(), 1);
        checkAmount(r.maxDiscount(), 1);
        checkAmount(r.minOrder(), 0);
        checkAmount(r.maxUses(), 1);
        int minOrder = r.minOrder() == null ? 0 : r.minOrder();
        require(r.amount() == null || minOrder > r.amount(), "The minimum order has to be more than the amount off.");
        require(r.lastDay() == null || !r.lastDay().isBefore(LocalDate.now(Coupon.INDIA)), "The last day can't be in the past.");
        require(!couponRepository.existsByCode(coupon.getCode()), "There is already a coupon with the code " + coupon.getCode() + ".");
        coupon.setPercent(r.percent());
        coupon.setAmount(r.amount());
        coupon.setMaxDiscount(r.percent() == null ? null : r.maxDiscount());
        coupon.setMinOrder(minOrder);
        coupon.setLastDay(r.lastDay());
        coupon.setMaxUses(r.maxUses());
        return CouponResponse.from(couponRepository.save(coupon), 0, true);
    }

    public void setActive(Long id, boolean active) {
        findForUpdate(id).setActive(active);
    }

    public void delete(Long id) {
        Coupon coupon = findForUpdate(id);
        require(!orderRepository.existsByCouponCode(coupon.getCode()), "An order used this coupon, so it can't be deleted. Switch it off instead.");
        couponRepository.delete(coupon);
    }

    private Coupon findForUpdate(Long id) {
        return couponRepository.findForUpdate(id)
                .orElseThrow(() -> new InvalidCouponException("This coupon has been deleted."));
    }

    private static void checkAmount(Integer value, int least) {
        require(value == null || (value >= least && value <= MOST), "Use whole numbers from " + least + " to 10,00,000.");
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new InvalidCouponException(message);
        }
    }
}
