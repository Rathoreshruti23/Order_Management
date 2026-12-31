package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.CartItemRequest;
import com.shrunity.Itfirm.DTO.request.CouponCheckRequest;
import com.shrunity.Itfirm.DTO.request.OrderRequest;
import com.shrunity.Itfirm.DTO.response.AdminOrderResponse;
import com.shrunity.Itfirm.DTO.response.CouponCheckResponse;
import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.DTO.response.PageResponse;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Service.OrderEmails.News;
import com.shrunity.Itfirm.entity.Coupon;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.OrderReturn;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.PaymentStatus;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidOrderException;
import com.shrunity.Itfirm.exception.OrderNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderService {

    // Keep in step with shrunity-store/src/config.js, which shows these to the customer
    private static final int FREE_SHIPPING_THRESHOLD = 1999;
    private static final int SHIPPING_FEE = 99;
    private static final String ONLINE = "ONLINE";

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final CartService cartService;
    private final StockService stockService;
    private final CouponService couponService;
    private final OrderAnnouncer announcer;
    private final RazorpayClient razorpay;

    /** COD, and ONLINE if Razorpay is set up. */
    public List<String> paymentMethods() {
        return razorpay.isAvailable() ? List.of("COD", ONLINE) : List.of("COD");
    }

    /**
     * Places the order at our own prices and empties the user's saved cart. An online order holds its items while
     * it waits for the payment, see PaymentService.
     */
    public OrderResponse place(User user, OrderRequest request) {
        if (!paymentMethods().contains(request.paymentMethod())) {
            throw new InvalidOrderException("Online payment isn't available right now. Choose cash on delivery.");
        }
        boolean withCoupon = request.couponCode() != null && !request.couponCode().isBlank();
        Coupon coupon = withCoupon ? couponService.find(user, request.couponCode(), true) : null; // has to come first
        List<OrderItem> items = request.items().stream().map(this::toOrderItem).toList();
        stockService.take(items);
        int subtotal = subtotal(items);
        int discount = coupon == null ? 0 : CouponService.discount(coupon, subtotal);
        int shippingFee = subtotal >= FREE_SHIPPING_THRESHOLD ? 0 : SHIPPING_FEE;

        CustomerOrder order = new CustomerOrder();
        order.setUser(user);
        order.setPaymentMethod(request.paymentMethod());
        order.setShippingAddress(request.shippingAddress());
        order.getItems().addAll(items);
        order.setShippingFee(shippingFee);
        order.setCouponCode(coupon == null ? null : coupon.getCode());
        order.setDiscount(discount);
        order.setTotal(subtotal - discount + shippingFee);
        boolean online = ONLINE.equals(request.paymentMethod());
        if (online) {
            order.setStatus(OrderStatus.AWAITING_PAYMENT);
            order.setPaymentStatus(PaymentStatus.UNPAID);
            order.setPaymentCheckAt(order.getCreatedAt().plus(Duration.ofMinutes(1)));
        }
        orderRepository.save(order);

        cartService.clear(user.getId());
        if (!online) {
            announcer.announce(News.PLACED, order);
        }
        return OrderResponse.from(order);
    }

    /** What a coupon would take off these items for this customer. */
    @Transactional(readOnly = true)
    public CouponCheckResponse checkCoupon(User user, CouponCheckRequest request) {
        Coupon coupon = couponService.find(user, request.code(), false);
        int subtotal = subtotal(request.items().stream().map(this::toOrderItem).toList());
        return new CouponCheckResponse(coupon.getCode(), CouponService.discount(coupon, subtotal));
    }

    private static int subtotal(List<OrderItem> items) {
        return items.stream().mapToInt(i -> i.getPrice() * i.getQuantity()).sum();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> list(User user) {
        return orderRepository.findByUserIdOrderByIdDesc(user.getId()).stream().map(OrderResponse::from).toList();
    }

    /** Customers can cancel their own order until it ships. */
    public OrderResponse cancel(User user, Long orderId) {
        CustomerOrder order = findOwnForUpdate(user, orderId);
        if (!OrderStatus.cancellableByCustomer(order.getStatus())) {
            throw new InvalidOrderException("This order can't be cancelled any more. Its status is "
                    + order.getStatus() + ".");
        }
        boolean announced = OrderStatus.PLACED.equals(order.getStatus()); // an unpaid order never was
        order.cancel();
        stockService.putBack(order.getItems());
        if (announced) {
            announcer.announce(News.CANCELLED_BY_CUSTOMER, order);
        }
        return OrderResponse.from(order);
    }

    /** Orders with a return somebody still has to act on. For admins. */
    @Transactional(readOnly = true)
    public PageResponse<AdminOrderResponse> listOpenReturns(int page, int size) {
        return PageResponse.from(orderRepository.findByOrderReturnStatusInOrderByIdDesc(OrderReturn.OPEN,
                pageable(page, size)).map(AdminOrderResponse::from));
    }

    private static Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
    }

    /** Every customer's orders, newest first, optionally with one status only. For admins. */
    @Transactional(readOnly = true)
    public PageResponse<AdminOrderResponse> listAll(String status, int page, int size) {
        Pageable pageable = pageable(page, size);
        Page<CustomerOrder> orders = status == null || status.isBlank()
                ? orderRepository.findAllByOrderByIdDesc(pageable)
                : orderRepository.findByStatusOrderByIdDesc(status, pageable);
        return PageResponse.from(orders.map(AdminOrderResponse::from));
    }

    /** For admins. */
    public AdminOrderResponse updateStatus(Long orderId, String status) {
        CustomerOrder order = findForUpdate(orderId);
        if (!OrderStatus.next(order.getStatus()).contains(status)) {
            throw new InvalidOrderException("An order with status " + order.getStatus()
                    + " can't be changed to " + status + ".");
        }
        // A shipped parcel isn't back yet, so its pieces are added by hand once they return
        if (OrderStatus.CANCELLED.equals(status) && OrderStatus.PLACED.equals(order.getStatus())) {
            stockService.putBack(order.getItems());
        }
        if (OrderStatus.CANCELLED.equals(status)) {
            order.cancel();
            announcer.announce(News.CANCELLED_BY_SHOP, order);
        } else {
            order.setStatus(status);
            if (OrderStatus.DELIVERED.equals(status)) {
                order.setDeliveredAt(Instant.now());
            } else if (OrderStatus.SHIPPED.equals(status)) {
                announcer.announce(News.SHIPPED, order);
            }
        }
        return AdminOrderResponse.from(order);
    }

    /** The customer's own order, locked. */
    CustomerOrder findOwnForUpdate(User user, Long orderId) {
        CustomerOrder order = findForUpdate(orderId);
        if (!order.getUser().getId().equals(user.getId())) {
            throw notFound(); // don't reveal that someone else's order exists
        }
        return order;
    }

    CustomerOrder findForUpdate(Long orderId) {
        return orderRepository.findForUpdate(orderId).orElseThrow(OrderService::notFound);
    }

    private static OrderNotFoundException notFound() {
        return new OrderNotFoundException("We couldn't find that order.");
    }

    private OrderItem toOrderItem(CartItemRequest line) {
        Product p = productRepository.findByIdAndCategoryIsNotNull(line.productId())
                .orElseThrow(() -> new InvalidOrderException(
                        "An item in your cart is no longer available. Remove it and try again."));
        if (p.getSizes() != null && !p.getSizes().isEmpty() && !p.getSizes().contains(line.size())) {
            throw new InvalidOrderException(p.getProductName() + " isn't available in size " + line.size() + ".");
        }
        if (p.getColors() != null && !p.getColors().isEmpty()
                && p.getColors().stream().noneMatch(c -> c.name().equals(line.color()))) {
            throw new InvalidOrderException(p.getProductName() + " isn't available in " + line.color() + ".");
        }
        return new OrderItem(p.getId(), p.getProductName(), p.getImage(),
                line.size(), line.color(), line.quantity(), p.getSellingPrice(), null, null);
    }
}
