package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidEmailConfirmationException;
import com.shrunity.Itfirm.util.LinkToken;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Checks that people own the address they signed up with. Until then they can shop, but get no order emails:
 * otherwise anyone could make the shop write to a stranger.
 */
@Service
@RequiredArgsConstructor
public class EmailConfirmationService {

    private static final Duration LINK_LIFETIME = Duration.ofHours(24);
    private static final Duration MIN_WAIT = Duration.ofMinutes(1);

    private final UserRepository userRepository;
    private final Mailer mailer;

    /** Whether to ask this customer to confirm. Never when emails are off, because no link could reach them. */
    public boolean isNeeded(User user) {
        return mailer.isAvailable() && !user.isEmailConfirmed();
    }

    /** Emails a new link, which replaces any earlier one. Not in a transaction: the link is saved, then sent. */
    public void sendLink(User user) {
        if (!isNeeded(user)) {
            return;
        }
        Instant now = Instant.now();
        if (user.getConfirmRequestedAt() != null && user.getConfirmRequestedAt().plus(MIN_WAIT).isAfter(now)) {
            throw new InvalidEmailConfirmationException(
                    "We've just sent you a link. Wait a minute before asking for another.");
        }
        String token = LinkToken.create();
        user.setConfirmTokenHash(LinkToken.hash(token));
        user.setConfirmRequestedAt(now);
        userRepository.save(user);
        // Nothing the customer typed goes in here: the address may be someone else's
        mailer.sendInBackground(user.getEmail(), "Confirm your email address", """
                Hello,

                Someone created a Shrunity account with this email address. If it was you, open this link to confirm it:

                %s

                The link works for %d hours.

                If it wasn't you, ignore this email and don't open the link.
                """.formatted(mailer.link("/confirm-email#token=" + token), LINK_LIFETIME.toHours()));
    }

    @Transactional
    public void confirm(String token) {
        User user = userRepository.findByConfirmTokenHash(LinkToken.hash(token))
                // Opening the link again after confirming is fine
                .filter(u -> u.isEmailConfirmed() || u.getConfirmRequestedAt().plus(LINK_LIFETIME).isAfter(Instant.now()))
                .orElseThrow(() -> new InvalidEmailConfirmationException(
                        "This link has expired or was replaced by a newer one."));
        user.setEmailConfirmed(true);
    }
}
