package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.WishlistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface WishlistRepository extends JpaRepository<WishlistItem, Long> {

    /** Oldest first, without products that are no longer in the store. */
    @Query("select w.product.id from WishlistItem w where w.user.email = :email and w.product.category is not null"
            + " order by w.id")
    List<Long> findProductIds(String email);

    @Modifying
    @Query("delete from WishlistItem w where w.product.id = :productId"
            + " and w.user.id = (select u.id from User u where u.email = :email)")
    void remove(String email, Long productId);
}
