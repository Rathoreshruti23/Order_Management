package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product,Long>, JpaSpecificationExecutor<Product> {
    Optional<Product> findByIdAndCategoryIsNotNull(Long id);

    List<Product> findByIdInAndCategoryIsNotNull(Collection<Long> ids);

    boolean existsByCategoryIsNotNull();

    //Product : entity class name that represent a table in db , Long : primary key in db

}
