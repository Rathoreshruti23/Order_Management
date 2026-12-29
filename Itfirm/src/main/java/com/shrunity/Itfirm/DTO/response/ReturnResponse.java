package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderReturn;

import java.time.Instant;
import java.util.List;

/** nextStatuses is what an admin can do next. */
public record ReturnResponse(String status, Instant requestedAt, String reason, String details, int refund,
                             String upiId, String note, boolean refundedByHand, List<String> nextStatuses) {

    /** Null if nothing is being returned. */
    static ReturnResponse from(CustomerOrder order) {
        OrderReturn r = order.getOrderReturn();
        return r == null ? null : new ReturnResponse(r.getStatus(), r.getRequestedAt(), r.getReason(), r.getDetails(),
                r.getRefund(), r.getUpiId(), r.getNote(), Boolean.TRUE.equals(r.getRefundedByHand()),
                r.next(order.isPaidOnline()));
    }
}
