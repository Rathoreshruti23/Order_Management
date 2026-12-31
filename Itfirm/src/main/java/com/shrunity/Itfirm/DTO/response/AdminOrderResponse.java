package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.ShippingAddress;

import java.time.Instant;
import java.util.List;

/** An order as an admin sees it: with the customer, and the statuses it can move to. */
public record AdminOrderResponse(Long id, Instant createdAt, String status, List<String> nextStatuses,
                                 String customerEmail, String paymentMethod, String paymentStatus,
                                 ShippingAddress shippingAddress,
                                 List<OrderItem> items, int shippingFee, String couponCode, int discount, int total, ReturnResponse orderReturn) {

    public static AdminOrderResponse from(CustomerOrder o) {
        return new AdminOrderResponse(o.getId(), o.getCreatedAt(), o.getStatus(), OrderStatus.next(o.getStatus()),
                o.getUser().getEmail(), o.getPaymentMethod(), o.getPaymentStatus(), o.getShippingAddress(),
                List.copyOf(o.getItems()), o.getShippingFee(), o.getCouponCode(), o.getDiscount(), o.getTotal(), ReturnResponse.from(o));
    }
}
