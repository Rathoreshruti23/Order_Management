package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.Subscriber;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SubscriberRepository extends JpaRepository<Subscriber, Long> {

    Optional<Subscriber> findByEmail(String email);

    Optional<Subscriber> findByConfirmToken(String confirmToken);

    long countByConfirmedTrue();

    /**
     * Notes that we email the link again, or returns 0 if they confirmed, the last one is newer than notAfter,
     * or they've had maxLinks.
     */
    @Transactional
    @Modifying
    @Query("update Subscriber s set s.requestedAt = :now, s.linksSent = s.linksSent + 1 where s.email = :email and s.confirmed = false"
            + " and s.requestedAt <= :notAfter and s.linksSent < :maxLinks")
    int askAgain(String email, Instant now, Instant notAfter, int maxLinks);

    /** Lets them ask again, because the link didn't leave our server. */
    @Transactional
    @Modifying
    @Query("update Subscriber s set s.requestedAt = :requestedAt, s.linksSent = s.linksSent - 1 where s.id = :id"
            + " and s.confirmed = false")
    void linkFailed(Long id, Instant requestedAt);

    @Transactional
    @Modifying
    @Query("delete from Subscriber s where s.token = :token")
    int unsubscribe(String token);

    @Transactional
    @Modifying
    @Query("delete from Subscriber s where s.confirmed = false and s.requestedAt < :before")
    void deleteUnconfirmed(Instant before);

    /** Who still has to get a newsletter, without those it failed for just now or who first need an earlier one. */
    @Query("select s from Subscriber s where s.confirmed = true and s.lastNewsletterId < :newsletterId"
            + " and s.lastNewsletterId >= :earlierId and (s.failedAt is null or s.failedAt < :failedBefore) order by s.failedAt, s.id")
    List<Subscriber> findWaiting(Long newsletterId, long earlierId, Instant failedBefore, Limit limit);

    @Query("select count(s) from Subscriber s where s.confirmed = true and s.lastNewsletterId < :newsletterId")
    int countWaiting(Long newsletterId);

    /** Returns 0 if they unsubscribed or another server already sends it to them. */
    @Transactional
    @Modifying
    @Query("update Subscriber s set s.lastNewsletterId = :newsletterId, s.failedAt = null where s.id = :id"
            + " and s.lastNewsletterId < :newsletterId")
    int startSending(Long id, Long newsletterId);

    @Transactional
    @Modifying
    @Query("update Subscriber s set s.lastNewsletterId = :previousId, s.failedAt = :now where s.id = :id")
    void sendingFailed(Long id, long previousId, Instant now);
}
