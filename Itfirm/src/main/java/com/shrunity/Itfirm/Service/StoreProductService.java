package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.StoreProductRequest;
import com.shrunity.Itfirm.DTO.response.StockLevel;
import com.shrunity.Itfirm.DTO.response.StoreProductResponse;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.ProductColor;
import com.shrunity.Itfirm.exception.InvalidProductException;
import com.shrunity.Itfirm.exception.ProductNotFoundException;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The storefront catalogue: only products that have a category. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreProductService {

    private static final String NEW_ARRIVALS = "new-arrivals";

    private final ProductRepository productRepository;
    private final StockService stockService;

    public record Filter(String category, String q, String sort, Integer maxPrice,
                         Boolean trending, Boolean isNew, Integer limit) {
    }

    public List<StoreProductResponse> list(Filter filter) {
        Pageable page = filter.limit() == null
                ? Pageable.unpaged()
                : PageRequest.of(0, Math.max(1, filter.limit()));
        List<Product> products = productRepository.findAll(matching(filter), page).getContent();
        Map<Long, List<StockLevel>> stock = stockService.levels(products.stream().map(Product::getId).toList());
        return products.stream().map(p -> StoreProductResponse.from(p, stock.get(p.getId()))).toList();
    }

    public StoreProductResponse get(Long id) {
        return withStock(find(id));
    }

    @Transactional
    public StoreProductResponse create(StoreProductRequest request) {
        Product product = new Product();
        // Required by the older product API; they don't apply to clothing
        product.setMfd("N/A");
        product.setExp("N/A");
        apply(request, product);
        return saveWithStock(product, request);
    }

    @Transactional
    public StoreProductResponse update(Long id, StoreProductRequest request) {
        Product product = productRepository.findStoreProductForUpdate(id).orElseThrow(StoreProductService::notFound);
        apply(request, product);
        return saveWithStock(product, request);
    }

    @Transactional
    public void delete(Long id) {
        productRepository.delete(find(id));
    }

    private Product find(Long id) {
        return productRepository.findByIdAndCategoryIsNotNull(id)
                .orElseThrow(StoreProductService::notFound);
    }

    private static ProductNotFoundException notFound() {
        return new ProductNotFoundException("We couldn't find that product.");
    }

    private StoreProductResponse saveWithStock(Product product, StoreProductRequest request) {
        Product saved = productRepository.save(product);
        stockService.update(saved, request.stock());
        return withStock(saved);
    }

    private StoreProductResponse withStock(Product p) {
        return StoreProductResponse.from(p, stockService.levels(List.of(p.getId())).get(p.getId()));
    }

    private void apply(StoreProductRequest r, Product p) {
        if (r.salePrice() != null && r.salePrice() > r.price()) {
            throw new InvalidProductException("The sale price can't be higher than the price.");
        }
        List<ProductColor> colors = r.colors().stream()
                .map(c -> new ProductColor(c.name().trim(), c.hex())).toList();
        if (colors.stream().map(c -> c.name().toLowerCase(Locale.ROOT)).distinct().count() < colors.size()) {
            throw new InvalidProductException("Each colour needs a different name.");
        }
        p.setProductName(r.name().trim());
        p.setCategory(r.category());
        p.setPrice(r.price());
        p.setSalePrice(r.salePrice());
        p.setSizes(r.sizes().stream().distinct().toList());
        p.setColors(colors);
        p.setImage(r.image());
        p.setDescription(r.description().trim());
        p.setTrending(r.trending());
        p.setNewArrival(r.isNew());
        p.getTags().clear();
        if (r.tags() != null) {
            // Search compares tags in lower case
            r.tags().stream().map(t -> t.trim().toLowerCase(Locale.ROOT)).distinct().forEach(p.getTags()::add);
        }
    }

    private Specification<Product> matching(Filter f) {
        return (root, query, cb) -> {
            Expression<Integer> sellingPrice = cb.coalesce(root.get("salePrice"), root.get("price"));
            List<Predicate> where = new ArrayList<>();
            where.add(cb.isNotNull(root.get("category")));

            if (NEW_ARRIVALS.equals(f.category())) {
                where.add(cb.isTrue(root.get("newArrival")));
            } else if (hasText(f.category())) {
                where.add(cb.equal(root.get("category"), f.category()));
            }
            if (hasText(f.q())) {
                String term = f.q().trim().toLowerCase(Locale.ROOT);
                String pattern = "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
                where.add(cb.or(
                        cb.like(cb.lower(root.get("productName")), pattern, '!'),
                        cb.like(cb.lower(root.get("category")), pattern, '!'),
                        cb.like(cb.lower(root.get("description")), pattern, '!'),
                        cb.isMember(term, root.<List<String>>get("tags"))));
            }
            if (f.maxPrice() != null) {
                where.add(cb.lessThanOrEqualTo(sellingPrice, f.maxPrice()));
            }
            if (Boolean.TRUE.equals(f.trending())) {
                where.add(cb.isTrue(root.get("trending")));
            }
            if (Boolean.TRUE.equals(f.isNew())) {
                where.add(cb.isTrue(root.get("newArrival")));
            }

            Order byId = cb.asc(root.get("id"));
            switch (f.sort() == null ? "" : f.sort()) {
                case "price-asc" -> query.orderBy(cb.asc(sellingPrice), byId);
                case "price-desc" -> query.orderBy(cb.desc(sellingPrice), byId);
                case "rating" -> query.orderBy(cb.desc(root.get("rating")), byId);
                default -> query.orderBy(byId);
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
