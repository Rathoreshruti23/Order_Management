package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.ReviewRequest;
import com.shrunity.Itfirm.DTO.response.MyReviewResponse;
import com.shrunity.Itfirm.DTO.response.PageResponse;
import com.shrunity.Itfirm.DTO.response.ReviewResponse;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.ReviewRepository;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.Review;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidReviewException;
import com.shrunity.Itfirm.exception.ProductNotFoundException;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Reviews by customers who received the product. Every change locks the product first, so that its rating, which is
 * kept with the product for sorting, always matches its reviews.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ReviewService {

    private static final int LATEST = 3;

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> list(Long productId, int page, int size) {
        return PageResponse.from(reviewRepository
                .findByProductIdAndHiddenFalseOrderByIdDesc(productId, pageable(page, size)).map(ReviewResponse::from));
    }

    /** For the home page. */
    @Transactional(readOnly = true)
    public List<ReviewResponse> latest() {
        return reviewRepository.findLatestWithText(Limit.of(LATEST)).stream().map(ReviewResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public MyReviewResponse mine(User user, Long productId) {
        Product product = productRepository.findByIdAndCategoryIsNotNull(productId).orElseThrow(ReviewService::noProduct);
        return answer(user, product, reviewRepository.findByProductIdAndUserId(productId, user.getId()).orElse(null));
    }

    /** Adds the customer's review, or changes the one they wrote before. */
    public MyReviewResponse save(User user, Long productId, ReviewRequest request) {
        Product product = productRepository.findStoreProductForUpdate(productId).orElseThrow(ReviewService::noProduct);
        if (!received(user, productId)) {
            throw new InvalidReviewException("You can review a product once your order has been delivered.");
        }
        Review review = reviewRepository.findByProductIdAndUserId(productId, user.getId()).orElseGet(() -> {
            Review added = new Review();
            added.setProduct(product);
            added.setUser(user);
            return added;
        });
        refuseIfHidden(review);
        review.setRating(request.rating());
        review.setText(request.text() == null || request.text().isBlank() ? null : request.text().strip());
        reviewRepository.save(review);
        updateRating(product);
        return answer(user, product, review);
    }

    public MyReviewResponse delete(User user, Long productId) {
        Product product = productRepository.findStoreProductForUpdate(productId).orElseThrow(ReviewService::noProduct);
        reviewRepository.findByProductIdAndUserId(productId, user.getId()).ifPresent(review -> {
            refuseIfHidden(review);
            reviewRepository.delete(review);
            updateRating(product);
        });
        return answer(user, product, null);
    }

    // Otherwise its author could delete it and write it again
    private static void refuseIfHidden(Review review) {
        if (review.isHidden()) {
            throw new InvalidReviewException("The shop has hidden this review, so it can't be changed.");
        }
    }

    /** All reviews, or only the hidden or visible ones. For admins. */
    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> listAll(Boolean hidden, int page, int size) {
        Pageable pageable = pageable(page, size);
        return PageResponse.from((hidden == null ? reviewRepository.findAllByOrderByIdDesc(pageable)
                : reviewRepository.findByHiddenOrderByIdDesc(hidden, pageable)).map(ReviewResponse::forAdmin));
    }

    /** For admins. */
    public ReviewResponse setHidden(Long productId, Long reviewId, boolean hidden) {
        Product product = productRepository.findForUpdate(productId).orElseThrow(ReviewService::noProduct);
        Review review = reviewRepository.findById(reviewId)
                .filter(r -> r.getProduct().getId().equals(productId))
                .orElseThrow(() -> new InvalidReviewException("The customer has deleted this review."));
        review.setHidden(hidden);
        updateRating(product);
        return ReviewResponse.forAdmin(review);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void clearUnexplainedRatings() {
        int cleared = productRepository.clearUnexplainedRatings();
        if (cleared > 0) {
            LoggerFactory.getLogger(ReviewService.class)
                    .info("Took away the ratings of {} products, because they didn't come from reviews", cleared);
        }
    }

    private void updateRating(Product product) {
        ReviewRepository.Score score = reviewRepository.score(product.getId());
        product.setReviewCount((int) score.count());
        product.setRating(score.average() == null ? 0 : Math.round(score.average() * 10) / 10.0);
    }

    private MyReviewResponse answer(User user, Product product, Review review) {
        return new MyReviewResponse(received(user, product.getId()), review == null ? null : ReviewResponse.from(review),
                product.getRating() == null ? 0 : product.getRating(),
                product.getReviewCount() == null ? 0 : product.getReviewCount());
    }

    private boolean received(User user, Long productId) {
        return orderRepository.existsWithProduct(user.getId(), productId, OrderStatus.DELIVERED);
    }

    private static Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
    }

    private static ProductNotFoundException noProduct() {
        return new ProductNotFoundException("We couldn't find that product.");
    }
}
