package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.StoreProductRequest;
import com.shrunity.Itfirm.DTO.response.StockLevel;
import com.shrunity.Itfirm.Repository.ProductStockRepository;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.ProductColor;
import com.shrunity.Itfirm.entity.ProductStock;
import com.shrunity.Itfirm.exception.InvalidOrderException;
import com.shrunity.Itfirm.exception.InvalidProductException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Changes to stock are always part of a larger change, such as placing an order, and are undone if it fails. */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class StockService {

    private final ProductStockRepository stockRepository;

    /** Stock by product ID. Products that aren't tracked are missing from the map. */
    public Map<Long, List<StockLevel>> levels(Collection<Long> productIds) {
        return stockRepository.findByProductIdInOrderById(productIds).stream()
                .collect(Collectors.groupingBy(s -> s.getProduct().getId(),
                        Collectors.mapping(s -> new StockLevel(s.getSize(), s.getColor(), s.getQuantity()),
                                Collectors.toList())));
    }

    /** Pieces left, or null if this product isn't tracked. */
    public static Integer available(List<StockLevel> levels, String size, String color) {
        if (levels == null) {
            return null;
        }
        return levels.stream().filter(l -> key(l.size(), l.color()).equals(key(size, color)))
                .mapToInt(StockLevel::quantity).findFirst().orElse(0);
    }

    /** Takes the ordered pieces out of stock, or fails if there aren't enough. */
    public void take(List<OrderItem> items) {
        byProduct(items).forEach((productId, lines) -> {
            Map<String, ProductStock> rows = lockedRows(productId);
            if (rows.isEmpty()) {
                return; // not tracked
            }
            for (OrderItem item : lines) {
                ProductStock row = rows.get(key(item.getSize(), item.getColor()));
                int left = row == null ? 0 : row.getQuantity();
                if (left < item.getQuantity()) {
                    String name = item.getName() + " (size " + item.getSize() + ", " + item.getColor() + ")";
                    throw new InvalidOrderException(left == 0
                            ? name + " is sold out. Remove it from your cart and try again."
                            : "There aren't enough of " + name + ": only " + left + " left.");
                }
                row.setQuantity(left - item.getQuantity());
                item.setStockTaken(true);
            }
        });
    }

    /** Returns the pieces of a cancelled order, unless they were never taken or that size or colour is gone. */
    public void putBack(List<OrderItem> items) {
        List<OrderItem> taken = items.stream().filter(i -> Boolean.TRUE.equals(i.getStockTaken())).toList();
        byProduct(taken).forEach((productId, lines) -> {
            Map<String, ProductStock> rows = lockedRows(productId);
            for (OrderItem item : lines) {
                ProductStock row = rows.get(key(item.getSize(), item.getColor()));
                if (row != null) {
                    row.setQuantity(row.getQuantity() + item.getQuantity());
                }
            }
        });
    }

    /**
     * Applies an admin's stock numbers and keeps one row per size and colour. Without numbers, a tracked
     * product keeps its stock (new combinations start at 0) and an untracked one stays untracked.
     */
    public void update(Product product, List<StoreProductRequest.Stock> requested) {
        Map<String, ProductStock> rows = lockedRows(product.getId());
        if (rows.isEmpty() && requested == null) {
            return;
        }
        Map<String, StoreProductRequest.Stock> wanted = new HashMap<>();
        if (requested != null) {
            requested.forEach(s -> wanted.put(key(s.size(), s.color()), s));
        }
        for (String size : product.getSizes()) {
            for (ProductColor color : product.getColors()) {
                StoreProductRequest.Stock change = wanted.remove(key(size, color.name()));
                ProductStock row = rows.remove(key(size, color.name()));
                if (row == null) {
                    stockRepository.save(new ProductStock(product, size, color.name(),
                            change == null ? 0 : change.quantity()));
                    continue;
                }
                row.setColor(color.name());
                if (change == null || change.quantity().equals(change.previous())) {
                    continue; // not edited: keep the current number, which orders may have lowered since
                }
                if (change.previous() != null && change.previous() != row.getQuantity()) {
                    throw new InvalidProductException("Stock for size " + size + ", " + color.name()
                            + " changed to " + row.getQuantity() + " while you were editing. Reload the page and try again.");
                }
                row.setQuantity(change.quantity());
            }
        }
        if (!wanted.isEmpty()) {
            throw new InvalidProductException("Stock was given for a size or colour this product doesn't have.");
        }
        stockRepository.deleteAll(rows.values());
    }

    private Map<String, ProductStock> lockedRows(Long productId) {
        return stockRepository.findForUpdate(productId).stream()
                .collect(Collectors.toMap(s -> key(s.getSize(), s.getColor()), s -> s, (a, b) -> a, HashMap::new));
    }

    // Always in order of product ID, so two orders for the same products can't block each other
    private static Map<Long, List<OrderItem>> byProduct(List<OrderItem> items) {
        return items.stream().collect(Collectors.groupingBy(OrderItem::getProductId, TreeMap::new, Collectors.toList()));
    }

    private static String key(String size, String color) {
        return size + "|" + color.trim().toLowerCase(Locale.ROOT);
    }
}
