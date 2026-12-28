package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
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

    boolean existsByCategoryIsNotNull();

    //Product : entity class name that represent a table in db , Long : primary key in db

}
