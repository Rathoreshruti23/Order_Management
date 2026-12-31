package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.DTO.response.DashboardResponse;
import com.shrunity.Itfirm.entity.ProductStock;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface ProductStockRepository extends JpaRepository<ProductStock, Long> {
    List<ProductStock> findByProductIdInOrderById(Collection<Long> productIds);

    /** Store products with at most this many pieces left in some size and colour, the most urgent first. */
    @Query("select new com.shrunity.Itfirm.DTO.response.DashboardResponse$LowStock(p.id, p.productName, p.image,"
            + " sum(case when s.quantity = 0 then 1L else 0L end), sum(case when s.quantity = 0 then 0L else 1L end))"
            + " from ProductStock s join s.product p where s.quantity <= :most and p.category is not null"
            + " group by p.id, p.productName, p.image"
            + " order by sum(case when s.quantity = 0 then 1L else 0L end) desc, count(s) desc, p.id")
    List<DashboardResponse.LowStock> findLow(int most, Limit limit);

    @Query("select count(distinct s.product.id) from ProductStock s where s.quantity <= :most and s.product.category is not null")
    long countLowProducts(int most);

    // Locked until the transaction ends, so two customers can't both buy the last piece
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ProductStock s where s.product.id = :productId order by s.id")
    List<ProductStock> findForUpdate(Long productId);
}
