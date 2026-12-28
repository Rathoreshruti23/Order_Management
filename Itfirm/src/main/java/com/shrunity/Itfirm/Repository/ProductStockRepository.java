package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.ProductStock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface ProductStockRepository extends JpaRepository<ProductStock, Long> {
    List<ProductStock> findByProductIdInOrderById(Collection<Long> productIds);

    // Locked until the transaction ends, so two customers can't both buy the last piece
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ProductStock s where s.product.id = :productId order by s.id")
    List<ProductStock> findForUpdate(Long productId);
}
