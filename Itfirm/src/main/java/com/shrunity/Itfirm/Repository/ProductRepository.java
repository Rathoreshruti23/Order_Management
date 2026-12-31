package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product,Long>, JpaSpecificationExecutor<Product> {
    Optional<Product> findByIdAndCategoryIsNotNull(Long id);

    List<Product> findByIdInAndCategoryIsNotNull(Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id and p.category is not null")
    Optional<Product> findStoreProductForUpdate(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findForUpdate(Long id);

    /** Takes away ratings that no review explains, such as the ones the demo products used to come with. */
    @Modifying
    @Query("update Product p set p.rating = 0, p.reviewCount = 0 where p.reviewCount > 0"
            + " and not exists (select r.id from Review r where r.product = p and r.hidden = false)")
    int clearUnexplainedRatings();

    boolean existsByCategoryIsNotNull();

    //Product : entity class name that represent a table in db , Long : primary key in db

}
