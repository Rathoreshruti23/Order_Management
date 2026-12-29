package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.NewsletterRepository;
import com.shrunity.Itfirm.Repository.SubscriberRepository;
import com.shrunity.Itfirm.entity.Newsletter;
import com.shrunity.Itfirm.entity.Subscriber;
import com.shrunity.Itfirm.exception.InvalidNewsletterException;
import com.shrunity.Itfirm.util.LinkToken;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Joining and leaving the newsletter. */
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    /** People who don't confirm are forgotten after this. */
    static final Duration LINK_LIFETIME = Duration.ofDays(7);
    // Stops someone filling an inbox by asking over and over
    private static final Duration MIN_WAIT = Duration.ofMinutes(1);

    private final SubscriberRepository subscriberRepository;
    private final NewsletterRepository newsletterRepository;
    private final Mailer mailer;

    /**
     * Emails a link to confirm, unless they are on the list. Runs in the background, so the caller can't tell from the
     * reply or its timing whether they are.
     */
    @Async
    public void subscribe(String email) {
        Instant now = Instant.now();
        if (subscriberRepository.findByEmail(email).isEmpty()) {
            try {
                subscriberRepository.save(new Subscriber(email, LinkToken.create(), now));
            } catch (DataIntegrityViolationException e) {
                return; // asked twice at the same moment, and the other one sends the email
            }
        } else if (subscriberRepository.askAgain(email, now, now.minus(MIN_WAIT)) == 0) {
            return;
        }
        subscriberRepository.findByEmail(email).ifPresent(s -> mailer.send(email, "Confirm your newsletter sign-up", """
                Hello,

                Someone asked for the Shrunity newsletter for this email address. If it was you, open this link to join:

                %s

                The link works for %d days.

                If it wasn't you, ignore this email and we won't write to you again.
                """.formatted(mailer.link("/newsletter/confirm#token=" + s.getToken()), LINK_LIFETIME.toDays())));
    }

    @Transactional
    public void confirm(String token) {
        Subscriber subscriber = subscriberRepository.findByToken(token == null ? "" : token)
                // Opening the link again after confirming is fine
                .filter(s -> s.isConfirmed() || s.getRequestedAt().plus(LINK_LIFETIME).isAfter(Instant.now()))
                .orElseThrow(() -> new InvalidNewsletterException(
                        "This link no longer works. Sign up again on our home page."));
        if (!subscriber.isConfirmed()) {
            subscriber.setConfirmed(true);
            // Newsletters from before they joined aren't for them
            subscriber.setLastNewsletterId(newsletterRepository.findFirstByOrderByIdDesc().map(Newsletter::getId).orElse(0L));
        }
    }

    /** Does nothing if they already left. */
    public void unsubscribe(String token) {
        subscriberRepository.unsubscribe(token == null ? "" : token);
    }
}
