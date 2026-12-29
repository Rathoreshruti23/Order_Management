package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.NewsletterRepository;
import com.shrunity.Itfirm.Repository.SubscriberRepository;
import com.shrunity.Itfirm.entity.Newsletter;
import com.shrunity.Itfirm.entity.Subscriber;
import com.shrunity.Itfirm.exception.InvalidNewsletterException;
import com.shrunity.Itfirm.util.LinkToken;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/** Joining and leaving the newsletter. */
@Service
public class SubscriptionService {

    /** People who don't confirm are forgotten after this. */
    static final Duration LINK_LIFETIME = Duration.ofDays(7);
    // Stops someone filling an inbox by asking over and over
    private static final Duration MIN_WAIT = Duration.ofDays(1);
    private static final int MAX_LINKS = 3;

    private final SubscriberRepository subscriberRepository;
    private final NewsletterRepository newsletterRepository;
    private final Mailer mailer;
    private final Mac mac;

    public SubscriptionService(SubscriberRepository subscriberRepository, NewsletterRepository newsletterRepository,
                               Mailer mailer, @Value("${jwt.secret}") String secret) throws GeneralSecurityException {
        this.subscriberRepository = subscriberRepository;
        this.newsletterRepository = newsletterRepository;
        this.mailer = mailer;
        this.mac = Mac.getInstance("HmacSHA256");
        this.mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    }

    /**
     * Emails a link to confirm, unless they are on the list. Runs in the background, so the caller can't tell from the
     * reply or its timing whether they are. Sends one link a day and three in all, until they are forgotten.
     */
    @Async
    public void subscribe(String email) {
        Instant now = Instant.now();
        if (subscriberRepository.findByEmail(email).isEmpty()) {
            try {
                subscriberRepository.save(new Subscriber(email, unsubscribeToken(email), LinkToken.create(), now));
            } catch (DataIntegrityViolationException e) {
                return; // asked twice at the same moment, and the other one sends the email
            }
        } else if (subscriberRepository.askAgain(email, now, now.minus(MIN_WAIT), MAX_LINKS) == 0) {
            return;
        }
        subscriberRepository.findByEmail(email).ifPresent(this::sendLink);
    }

    private void sendLink(Subscriber s) {
        Mailer.Result result = mailer.send(s.getEmail(), "Confirm your newsletter sign-up", """
                Hello,

                Someone asked for the Shrunity newsletter for this email address. If it was you, open this link to join:

                %s

                The link works for %d days.

                If it wasn't you, ignore this email and you won't get the newsletter.
                """.formatted(mailer.link("/newsletter/confirm#token=" + s.getConfirmToken()), LINK_LIFETIME.toDays()));
        if (result == Mailer.Result.FAILED) {
            subscriberRepository.linkFailed(s.getId(), Instant.now().minus(MIN_WAIT).plus(Duration.ofMinutes(1)));
        }
    }

    /** Worked out from the address, so it's the same if they leave, which deletes them, and join again. */
    private synchronized String unsubscribeToken(String email) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(("newsletter:" + email).getBytes(StandardCharsets.UTF_8)));
    }

    @Transactional
    public void confirm(String token) {
        Subscriber subscriber = subscriberRepository.findByConfirmToken(token == null ? "" : token)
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

    public void unsubscribe(String token) {
        if (subscriberRepository.unsubscribe(token == null ? "" : token) == 0) {
            throw new InvalidNewsletterException("This link doesn't match anyone on our list. If you've already"
                    + " unsubscribed, there's nothing left to do. If you still get newsletters, use the link in the latest one.");
        }
    }
}
