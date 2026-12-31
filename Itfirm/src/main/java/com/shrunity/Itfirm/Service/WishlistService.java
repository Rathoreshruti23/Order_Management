package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Repository.WishlistRepository;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.entity.WishlistItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class WishlistService {

    private final WishlistRepository wishlistRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    /** The IDs of the saved products, oldest first. */
    @Transactional(readOnly = true)
    public List<Long> get(String email) {
        return wishlistRepository.findProductIds(email);
    }

    /** Saves these too, and returns the whole wishlist. Products that aren't in the store are skipped. */
    public List<Long> add(String email, List<Long> productIds) {
        // Locked, so that the same product can't be added twice at the same moment
        User user = userRepository.findByEmailForUpdate(email).orElseThrow();
        Set<Long> missing = new LinkedHashSet<>(productIds);
        wishlistRepository.findProductIds(email).forEach(missing::remove);
        Map<Long, Product> products = productRepository.findByIdInAndCategoryIsNotNull(missing).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        missing.stream().filter(products::containsKey)
                .forEach(id -> wishlistRepository.save(new WishlistItem(user, products.get(id))));
        return wishlistRepository.findProductIds(email);
    }

    public void remove(String email, Long productId) {
        wishlistRepository.remove(email, productId);
    }
}
