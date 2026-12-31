package com.shrunity.Itfirm.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.ColumnDefault;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders", indexes = {@Index(name = "idx_orders_payment_check_at", columnList = "paymentCheckAt"),
        @Index(name = "idx_orders_created_at", columnList = "createdAt"),
        @Index(name = "idx_orders_coupon_code", columnList = "couponCode")})
@Getter
@Setter
public class CustomerOrder {

    private static final Duration TIME_TO_PAY = Duration.ofMinutes(30);
    private static final int DAYS_TO_RETURN = 7;
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    // Plain text, shown to the customer as is. With an enum, Hibernate adds a database rule
    // that would reject any status introduced later.
    @Column(nullable = false, length = 20)
    private String status = OrderStatus.PLACED;

    @Column(nullable = false)
    private String paymentMethod;

    @Embedded
    private ShippingAddress shippingAddress;

    @ElementCollection
    @CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    @BatchSize(size = 100)
    private List<OrderItem> items = new ArrayList<>();

    @Column(nullable = false)
    private int shippingFee;

    /** Null without a coupon. */
    @Column(length = 20)
    private String couponCode;

    /** What the coupon took off the items. */
    @Column(nullable = false)
    @ColumnDefault("0") // for orders from before coupons existed
    private int discount;

    @Column(nullable = false)
    private int total;

    /** See PaymentStatus. Null for cash on delivery. */
    @Column(length = 20)
    private String paymentStatus;

    @Column(length = 40, unique = true)
    private String razorpayOrderId;

    @Column(length = 40)
    private String razorpayPaymentId;

    /** When PaymentJob should next look at this order, or null if its payment is settled. */
    private Instant paymentCheckAt;

    /** Null until delivered, and for orders delivered before returns existed. */
    private Instant deliveredAt;

    /** Null unless the customer asked to return something. */
    @Embedded
    private OrderReturn orderReturn;

    /** Until when the customer can ask for a return, or null if they can't. One request per order. */
    public Instant returnBefore() {
        if (!OrderStatus.DELIVERED.equals(status) || deliveredAt == null || orderReturn != null) {
            return null;
        }
        // All of the last day counts, because customers see only the date
        Instant end = deliveredAt.atZone(INDIA).toLocalDate().plusDays(DAYS_TO_RETURN + 1).atStartOfDay(INDIA)
                .toInstant().minusSeconds(1);
        return Instant.now().isBefore(end) ? end : null;
    }

    /** What the customer really paid for items with these prices: each carries its share of the discount. */
    public int paidFor(int prices) {
        int subtotal = total - shippingFee + discount;
        return prices - (int) ((long) prices * discount / subtotal);
    }

    public boolean isPaidOnline() {
        return PaymentStatus.PAID.equals(paymentStatus);
    }

    /** How long the customer has to pay online. The items are held for them until then. */
    public Instant payBefore() {
        return createdAt.plus(TIME_TO_PAY);
    }

    /** Cancels the order. If it was paid online, PaymentJob then sends the money back. */
    public void cancel() {
        status = OrderStatus.CANCELLED;
        if (PaymentStatus.PAID.equals(paymentStatus)) {
            paymentStatus = PaymentStatus.REFUND_DUE;
            paymentCheckAt = Instant.now();
        }
    }
}
