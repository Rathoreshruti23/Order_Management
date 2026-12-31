package com.shrunity.Itfirm.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** A customer's request to send items of a delivered order back. Which items is in OrderItem.returnQuantity. */
@Embeddable
@Getter
@Setter
public class OrderReturn {

    public static final String REQUESTED = "Requested";
    public static final String APPROVED = "Approved";
    /** The items have arrived. PaymentJob sends the money of an online order; an admin sends it otherwise. */
    public static final String REFUND_DUE = "Refund due";
    public static final String REFUNDED = "Refunded";
    public static final String DECLINED = "Declined";

    /** The ones somebody still has to act on. */
    public static final List<String> OPEN = List.of(REQUESTED, APPROVED, REFUND_DUE);

    private static final Duration TIME_FOR_RAZORPAY = Duration.ofHours(1);

    @Column(name = "return_status", length = 20)
    private String status;

    @Column(name = "return_requested_at")
    private Instant requestedAt;

    @Column(name = "return_reason", length = 40)
    private String reason;

    @Column(name = "return_details", length = 500)
    private String details;

    /** What the customer paid for the returned items, in rupees. Shipping isn't refunded. */
    @Column(name = "return_refund")
    private Integer refund;

    /** Where to send the money of an order that was paid in cash. */
    @Column(name = "return_upi_id", length = 100)
    private String upiId;

    /** Why the shop declined it, for the customer. */
    @Column(name = "return_note", length = 500)
    private String note;

    /** Null for returns received before this was recorded. */
    @Column(name = "return_received_at")
    private Instant receivedAt;

    /** What Razorpay had already sent back when the items arrived, in paise, for example as an apology. Null until
     * PaymentJob has looked. */
    @Column(name = "return_refunded_before")
    private Long refundedBefore;

    /** Whether an admin sent the money themselves. */
    @Column(name = "return_refunded_by_hand")
    private Boolean refundedByHand;

    /** What an admin can change the status to. */
    public List<String> next(boolean paidOnline) {
        return switch (status) {
            case REQUESTED -> List.of(APPROVED, DECLINED);
            case APPROVED -> List.of(REFUND_DUE, DECLINED);
            // Razorpay gets time to send it first, or the customer could be paid twice
            case REFUND_DUE -> paidOnline && receivedAt != null
                    && Instant.now().isBefore(receivedAt.plus(TIME_FOR_RAZORPAY))
                    ? List.of() : List.of(REFUNDED);
            default -> List.of();
        };
    }
}
