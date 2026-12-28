package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.ShippingAddress;

import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, Instant createdAt, String status, String paymentMethod,
                            ShippingAddress shippingAddress, List<OrderItem> items, int shippingFee, int total) {

    public static OrderResponse from(CustomerOrder o) {
        return new OrderResponse(o.getId(), o.getCreatedAt(), o.getStatus(), o.getPaymentMethod(),
                o.getShippingAddress(), List.copyOf(o.getItems()), o.getShippingFee(), o.getTotal());
    }
}
