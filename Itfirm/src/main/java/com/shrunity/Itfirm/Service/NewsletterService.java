package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.NewsletterRequest;
import com.shrunity.Itfirm.DTO.response.NewslettersResponse;
import com.shrunity.Itfirm.Repository.NewsletterRepository;
import com.shrunity.Itfirm.Repository.SubscriberRepository;
import com.shrunity.Itfirm.entity.Newsletter;
import com.shrunity.Itfirm.entity.Subscriber;
import com.shrunity.Itfirm.exception.EmailsOffException;
import com.shrunity.Itfirm.exception.InvalidNewsletterException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Writing and sending newsletters. */
@Service
@RequiredArgsConstructor
public class NewsletterService {

    private static final Duration WAIT_AFTER_FAILURE = Duration.ofHours(1);
    // Without anyone getting it. More than a day, because daily limits of email providers can stop us that long
    private static final Duration GIVE_UP_AFTER = Duration.ofDays(2);
    private static final int BATCH = 100;
    // So many in a row mean that the mail server is down or our daily limit is reached, not that an address is wrong
    private static final int MAX_FAILURES = 3;
    private static final Duration PAUSE = Duration.ofMinutes(10);

    private final NewsletterRepository newsletterRepository;
    private final SubscriberRepository subscriberRepository;
    private final Mailer mailer;

    /** Not before this, because the mail server had trouble. */
    private volatile Instant pausedUntil = Instant.MIN;

    public NewslettersResponse list() {
        return new NewslettersResponse(subscriberRepository.countByConfirmedTrue(), mailer.isAvailable(),
                newsletterRepository.findTop20ByOrderByIdDesc().stream().map(NewslettersResponse.Item::from).toList());
    }

    /** Has NewsletterJob send it to every subscriber. */
    public NewslettersResponse.Item create(NewsletterRequest request) {
        Newsletter newsletter = checked(request);
        if (subscriberRepository.countByConfirmedTrue() == 0) {
            throw new InvalidNewsletterException("Nobody has joined the newsletter yet.");
        }
        newsletterRepository.findFirstByOrderByIdDesc().filter(last -> last.getSubject().equals(newsletter.getSubject())
                && last.getText().equals(newsletter.getText())).ifPresent(last -> {
            throw new InvalidNewsletterException("You've already sent this newsletter.");
        });
        return NewslettersResponse.Item.from(newsletterRepository.save(newsletter));
    }

    public void sendTest(String to, NewsletterRequest request) {
        Newsletter newsletter = checked(request);
        mailer.sendInBackground(to, "Test: " + newsletter.getSubject(),
                write(newsletter, "(each subscriber's own link goes here)"));
    }

    private Newsletter checked(NewsletterRequest request) {
        if (!mailer.isAvailable()) {
            throw new EmailsOffException("Emails aren't set up on the server, so newsletters can't be sent.");
        }
        String subject = request.subject() == null ? "" : request.subject().strip();
        String text = request.text() == null ? "" : request.text().strip();
        if (subject.isEmpty() || text.isEmpty()) {
            throw new InvalidNewsletterException("Write a subject and a message.");
        }
        if (subject.length() > 150 || text.length() > 10_000) {
            throw new InvalidNewsletterException("Use at most 150 characters for the subject and 10,000 for the message.");
        }
        if (subject.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidNewsletterException("The subject has to fit on one line.");
        }
        return new Newsletter(subject, text);
    }

    private String write(Newsletter newsletter, String unsubscribeLink) {
        return newsletter.getText() + """


                --
                You get this email because you joined the Shrunity newsletter.
                Unsubscribe: %s
                """.formatted(unsubscribeLink);
    }

    /** Sends what is waiting. Called by NewsletterJob. */
    void sendWaiting() {
        subscriberRepository.deleteUnconfirmed(Instant.now().minus(SubscriptionService.LINK_LIFETIME));
        if (!mailer.isAvailable()) {
            return;
        }
        long earlierId = 0; // the newsletter before it, if that isn't finished
        for (Newsletter newsletter : newsletterRepository.findByFinishedAtIsNullOrderById()) {
            Long id = newsletter.getId();
            if (Instant.now().isAfter(pausedUntil)) {
                sendToAll(newsletter, earlierId);
            }
            int waiting = subscriberRepository.countWaiting(id);
            if (waiting == 0 || (earlierId == 0 && newsletterRepository.isStuck(id, Instant.now().minus(GIVE_UP_AFTER)))) {
                newsletterRepository.finish(id, Instant.now(), waiting);
            } else {
                earlierId = id;
            }
        }
    }

    private void sendToAll(Newsletter newsletter, long earlierId) {
        Long id = newsletter.getId();
        int failuresInARow = 0;
        List<Subscriber> batch;
        do {
            batch = subscriberRepository.findWaiting(id, earlierId, Instant.now().minus(WAIT_AFTER_FAILURE), Limit.of(BATCH));
            for (Subscriber subscriber : batch) {
                // Noted before sending: if the server stops in between, one person misses it instead of getting it twice
                if (subscriberRepository.startSending(subscriber.getId(), id) == 0) {
                    continue;
                }
                Mailer.Result result = mailer.send(subscriber.getEmail(), newsletter.getSubject(),
                        write(newsletter, mailer.link("/newsletter/unsubscribe#token=" + subscriber.getToken())));
                if (result == Mailer.Result.SENT) {
                    newsletterRepository.countSent(id, Instant.now());
                    failuresInARow = 0;
                    continue;
                }
                if (result == Mailer.Result.FAILED) {
                    subscriberRepository.sendingFailed(subscriber.getId(), subscriber.getLastNewsletterId(), Instant.now());
                } else {
                    newsletterRepository.countFailed(id); // trying again could send it twice
                }
                if (++failuresInARow == MAX_FAILURES) {
                    pausedUntil = Instant.now().plus(PAUSE);
                    return;
                }
            }
        } while (!batch.isEmpty());
    }
}
