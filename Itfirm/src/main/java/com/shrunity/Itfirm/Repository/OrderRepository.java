package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.CustomerOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {
    List<CustomerOrder> findByUserIdOrderByIdDesc(Long userId);

    @EntityGraph(attributePaths = "user")
    Page<CustomerOrder> findAllByOrderByIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<CustomerOrder> findByStatusOrderByIdDesc(String status, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<CustomerOrder> findByOrderReturnStatusInOrderByIdDesc(Collection<String> statuses, Pageable pageable);

    @Query("select o.id from CustomerOrder o where o.paymentCheckAt <= :now order by o.paymentCheckAt")
    List<Long> findDueForPaymentCheck(Instant now, Limit limit);

    @Query("select count(o) > 0 from CustomerOrder o join o.items i"
            + " where o.user.id = :userId and i.productId = :productId and o.status = :status")
    boolean existsWithProduct(Long userId, Long productId, String status);

    /** counted leaves out the orders with the given status. */
    record CouponUse(String code, long all, long counted) {
    }

    @Query("select new com.shrunity.Itfirm.Repository.OrderRepository$CouponUse(o.couponCode, count(o),"
            + " sum(case when o.status = :notCounted then 0L else 1L end))"
            + " from CustomerOrder o where o.couponCode is not null group by o.couponCode")
    List<CouponUse> countCouponUses(String notCounted);

    boolean existsByCouponCode(String couponCode);

    boolean existsByUserIdAndCouponCodeAndStatusNot(Long userId, String couponCode, String status);

    long countByCouponCodeAndStatusNot(String couponCode, String status);

    // Locked, so a customer cancelling and an admin shipping at the same moment can't both succeed
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findForUpdate(Long id);
}
