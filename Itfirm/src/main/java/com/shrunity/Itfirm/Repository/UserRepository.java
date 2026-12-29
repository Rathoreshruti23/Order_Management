package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForUpdate(String email);

    // Locked, so a reset link can't be used twice at the same moment
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByResetTokenHash(String resetTokenHash);

    Optional<User> findByConfirmTokenHash(String confirmTokenHash);
}
