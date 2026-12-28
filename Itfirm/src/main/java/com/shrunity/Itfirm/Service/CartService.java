package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.CartItemRequest;
import com.shrunity.Itfirm.DTO.response.CartResponse;
import com.shrunity.Itfirm.DTO.response.StockLevel;
import com.shrunity.Itfirm.Repository.CartRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.entity.Cart;
import com.shrunity.Itfirm.entity.CartItem;
import com.shrunity.Itfirm.entity.Product;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class CartService {

    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final StockService stockService;

    /** The saved cart at today's prices. Products no longer in the store are left out. */
    @Transactional(readOnly = true)
    public CartResponse get(Long userId) {
        List<CartItem> items = cartRepository.findById(userId).map(Cart::getItems).orElse(List.of());
        List<Long> ids = items.stream().map(CartItem::getProductId).distinct().toList();
        Map<Long, Product> products = productRepository.findByIdInAndCategoryIsNotNull(ids).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        Map<Long, List<StockLevel>> stock = stockService.levels(ids);

        return new CartResponse(items.stream()
                .filter(item -> products.containsKey(item.getProductId()))
                .map(item -> {
                    Product p = products.get(item.getProductId());
                    return new CartResponse.Item(p.getId(), p.getProductName(), p.getImage(),
                            p.getSellingPrice(), p.getPrice(), item.getSize(), item.getColor(), item.getQuantity(),
                            StockService.available(stock.get(p.getId()), item.getSize(), item.getColor()));
                })
                .toList());
    }

    /** Replaces the whole saved cart. */
    public void save(Long userId, List<CartItemRequest> items) {
        Cart cart = cartRepository.findById(userId).orElseGet(() -> new Cart(userId));
        cart.getItems().clear();
        items.forEach(i -> cart.getItems().add(new CartItem(i.productId(), i.size(), i.color(), i.quantity())));
        cartRepository.save(cart);
    }

    public void clear(Long userId) {
        cartRepository.findById(userId).ifPresent(cart -> cart.getItems().clear());
    }
}
