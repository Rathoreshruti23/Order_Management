package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.ShippingAddress;

import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, Instant createdAt, String status, String paymentMethod,
                            ShippingAddress shippingAddress, List<OrderItem> items, int shippingFee, String couponCode,
                            int discount, int total,
                            boolean cancellable, String paymentStatus, Instant payBefore,
                            Instant returnBefore, ReturnResponse orderReturn) {

    public static OrderResponse from(CustomerOrder o) {
        return new OrderResponse(o.getId(), o.getCreatedAt(), o.getStatus(), o.getPaymentMethod(),
                o.getShippingAddress(), List.copyOf(o.getItems()), o.getShippingFee(),
                o.getCouponCode(), o.getDiscount(), o.getTotal(),
                OrderStatus.cancellableByCustomer(o.getStatus()), o.getPaymentStatus(),
                OrderStatus.AWAITING_PAYMENT.equals(o.getStatus()) ? o.payBefore() : null,
                o.returnBefore(), ReturnResponse.from(o));
    }
}
