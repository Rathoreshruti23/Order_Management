package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.Newsletter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NewsletterRepository extends JpaRepository<Newsletter, Long> {

    List<Newsletter> findTop20ByOrderByIdDesc();

    Optional<Newsletter> findFirstByOrderByIdDesc();

    List<Newsletter> findByFinishedAtIsNullOrderById();

    @Transactional
    @Modifying
    @Query("update Newsletter n set n.sent = n.sent + 1, n.lastSentAt = :now where n.id = :id")
    void countSent(Long id, Instant now);

    @Transactional
    @Modifying
    @Query("update Newsletter n set n.failed = n.failed + 1 where n.id = :id")
    void countFailed(Long id);

    @Transactional
    @Modifying
    @Query("update Newsletter n set n.finishedAt = :now, n.failed = n.failed + :missed where n.id = :id and n.finishedAt is null")
    void finish(Long id, Instant now, int missed);

    /** Whether nobody got it since then. */
    @Query("select count(n) > 0 from Newsletter n where n.id = :id and coalesce(n.lastSentAt, n.createdAt) < :since")
    boolean isStuck(Long id, Instant since);
}
