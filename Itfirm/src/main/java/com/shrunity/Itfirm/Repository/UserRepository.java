package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByGoogleId(String googleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForUpdate(String email);

    // Locked, so a reset link can't be used twice at the same moment
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByResetTokenHash(String resetTokenHash);

    Optional<User> findByConfirmTokenHash(String confirmTokenHash);

    /** Saves a new confirmation link, or returns 0 if the last one is newer than notAfter. One step, so that
     * requests arriving together can't all pass. */
    @Transactional
    @Modifying
    @Query("update User u set u.confirmTokenHash = :hash, u.confirmRequestedAt = :now where u.id = :id"
            + " and (u.confirmRequestedAt is null or u.confirmRequestedAt <= :notAfter)")
    int saveConfirmToken(Long id, String hash, Instant now, Instant notAfter);
}
