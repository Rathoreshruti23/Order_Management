package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.Review;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    /** average is null without reviews. */
    record Score(long count, Double average) {
    }

    @EntityGraph(attributePaths = {"user", "product"})
    Page<Review> findByProductIdAndHiddenFalseOrderByIdDesc(Long productId, Pageable pageable);

    Optional<Review> findByProductIdAndUserId(Long productId, Long userId);

    @Query("select new com.shrunity.Itfirm.Repository.ReviewRepository$Score(count(r), avg(r.rating)) from Review r"
            + " where r.product.id = :productId and r.hidden = false")
    Score score(Long productId);

    @EntityGraph(attributePaths = {"user", "product"})
    @Query("select r from Review r where r.hidden = false and r.text is not null and r.product.category is not null"
            + " order by r.id desc")
    List<Review> findLatestWithText(Limit limit);

    @EntityGraph(attributePaths = {"user", "product"})
    Page<Review> findAllByOrderByIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "product"})
    Page<Review> findByHiddenOrderByIdDesc(boolean hidden, Pageable pageable);
}
