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
    @Query("update Newsletter n set n.sent = n.sent + 1 where n.id = :id")
    void countSent(Long id);

    @Transactional
    @Modifying
    @Query("update Newsletter n set n.finishedAt = :now, n.failed = :failed where n.id = :id and n.finishedAt is null")
    void finish(Long id, Instant now, int failed);
}
