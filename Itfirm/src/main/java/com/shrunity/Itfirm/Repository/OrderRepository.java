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

    long countByStatus(String status);

    long countByOrderReturnStatusIn(Collection<String> statuses);

    /** What the dashboard needs of an order. */
    record Sale(Instant createdAt, int total) {
    }

    @Query("select new com.shrunity.Itfirm.Repository.OrderRepository$Sale(o.createdAt, o.total)"
            + " from CustomerOrder o where o.status in :statuses and o.createdAt >= :from and o.createdAt < :to")
    List<Sale> findSales(Collection<String> statuses, Instant from, Instant to);

    /**
     * The refunds for items that came back in this time, whenever they were ordered. Returns from before the arrival
     * was recorded go by the day they were asked for.
     */
    @Query("select coalesce(sum(o.orderReturn.refund), 0) from CustomerOrder o where o.orderReturn.status in :returned"
            + " and coalesce(o.orderReturn.receivedAt, o.orderReturn.requestedAt) >= :from"
            + " and coalesce(o.orderReturn.receivedAt, o.orderReturn.requestedAt) < :to")
    long sumRefunds(Collection<String> returned, Instant from, Instant to);

    /** pieces leaves out the ones that were sent back. name and image are as they were when ordered. */
    record SoldProduct(Long productId, String name, String image, long pieces) {
    }

    @Query("select new com.shrunity.Itfirm.Repository.OrderRepository$SoldProduct(i.productId, max(i.name), max(i.image),"
            + " sum(i.quantity - case when o.orderReturn.status in :returned then coalesce(i.returnQuantity, 0) else 0 end))"
            + " from CustomerOrder o join o.items i"
            + " where o.status in :statuses and o.createdAt >= :from and o.createdAt < :to group by i.productId"
            + " having sum(i.quantity - case when o.orderReturn.status in :returned then coalesce(i.returnQuantity, 0) else 0 end) > 0"
            + " order by sum(i.quantity - case when o.orderReturn.status in :returned then coalesce(i.returnQuantity, 0) else 0 end) desc,"
            + " i.productId")
    List<SoldProduct> findBestSellers(Collection<String> statuses, Collection<String> returned, Instant from, Instant to,
                                      Limit limit);

    // Locked, so a customer cancelling and an admin shipping at the same moment can't both succeed
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findForUpdate(Long id);
}
