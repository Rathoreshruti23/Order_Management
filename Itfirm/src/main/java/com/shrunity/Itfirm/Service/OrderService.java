package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.CartItemRequest;
import com.shrunity.Itfirm.DTO.request.OrderRequest;
import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidOrderException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderService {

    // Keep in step with shrunity-store/src/config.js, which shows these to the customer
    private static final int FREE_SHIPPING_THRESHOLD = 1999;
    private static final int SHIPPING_FEE = 99;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final CartService cartService;

    /** Places the order at our own prices and empties the user's saved cart. */
    public OrderResponse place(User user, OrderRequest request) {
        List<OrderItem> items = request.items().stream().map(this::toOrderItem).toList();
        int subtotal = items.stream().mapToInt(i -> i.getPrice() * i.getQuantity()).sum();
        int shippingFee = subtotal >= FREE_SHIPPING_THRESHOLD ? 0 : SHIPPING_FEE;

        CustomerOrder order = new CustomerOrder();
        order.setUser(user);
        order.setPaymentMethod(request.paymentMethod());
        order.setShippingAddress(request.shippingAddress());
        order.getItems().addAll(items);
        order.setShippingFee(shippingFee);
        order.setTotal(subtotal + shippingFee);
        orderRepository.save(order);

        cartService.clear(user.getId());
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> list(User user) {
        return orderRepository.findByUserIdOrderByIdDesc(user.getId()).stream().map(OrderResponse::from).toList();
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
                line.size(), line.color(), line.quantity(), p.getSellingPrice());
    }
}
