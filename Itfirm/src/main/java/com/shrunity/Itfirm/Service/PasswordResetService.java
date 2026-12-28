package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidPasswordResetException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    static final Duration LINK_LIFETIME = Duration.ofMinutes(30);
    // Stops someone filling a customer's inbox by asking over and over
    static final Duration MIN_WAIT = Duration.ofMinutes(1);

    private final SecureRandom random = new SecureRandom();
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transaction;
    private final JavaMailSender mailSender; // null when no mail server is set
    private final String from;
    private final String storefrontUrl;
    private final boolean logLink;

    public PasswordResetService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                TransactionTemplate transaction, ObjectProvider<JavaMailSender> mailSender,
                                @Value("${app.mail.from:}") String from,
                                @Value("${app.storefront-url:}") String storefrontUrl,
                                @Value("${app.password-reset.log-link:false}") boolean logLink) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.transaction = transaction;
        this.mailSender = mailSender.getIfAvailable();
        this.from = from.trim();
        this.storefrontUrl = storefrontUrl.trim().replaceAll("/+$", "");
        this.logLink = logLink;
        if (!isAvailable()) {
            log.warn("Password reset is off: set SPRING_MAIL_HOST, MAIL_FROM and STOREFRONT_URL to turn it on.");
        }
    }

    public boolean isAvailable() {
        return !storefrontUrl.isEmpty() && (canSendMail() || logLink);
    }

    private boolean canSendMail() {
        return mailSender != null && !from.isEmpty();
    }

    /**
     * Emails a reset link if there is an account for this address. Runs in the background, so the caller can't
     * tell from the reply or its timing whether the account exists.
     */
    @Async
    public void sendLink(String email) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        // Saved before sending, so a slow mail server doesn't hold a database lock
        String recipient = transaction.execute(status -> saveToken(email, token));
        if (recipient == null) {
            return;
        }
        // After the #, so browsers don't send the token to web servers or other sites
        String link = storefrontUrl + "/reset-password#token=" + token;
        if (!canSendMail()) {
            log.info("No mail server is set. Password reset link for {}: {}", recipient, link);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject("Reset your Shrunity password");
        message.setText("""
                Hello,

                Someone asked to reset the password of your Shrunity account. To choose a new one, open this link:

                %s

                It works once, for the next %d minutes.

                If this wasn't you, ignore this email and your password stays the same.
                """.formatted(link, LINK_LIFETIME.toMinutes()));
        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.error("Couldn't send a password reset email", e);
        }
    }

    /** Returns the account's own address, or null if nothing should be sent. */
    private String saveToken(String email, String token) {
        User user = userRepository.findByEmailForUpdate(email).orElse(null);
        Instant now = Instant.now();
        if (user == null || !user.isEnabled() || (user.getResetRequestedAt() != null
                && user.getResetRequestedAt().plus(MIN_WAIT).isAfter(now))) {
            return null;
        }
        user.setResetTokenHash(hash(token)); // replaces, and so cancels, any earlier link
        user.setResetRequestedAt(now);
        return user.getEmail();
    }

    @Transactional
    public void reset(String token, String password) {
        checkPassword(password);
        User user = userRepository.findByResetTokenHash(hash(token == null ? "" : token))
                .filter(u -> u.isEnabled() && u.getResetRequestedAt().plus(LINK_LIFETIME).isAfter(Instant.now()))
                .orElseThrow(() -> new InvalidPasswordResetException(
                        "This reset link has expired or was already used. Ask for a new one."));
        user.setPassword(passwordEncoder.encode(password)); // also ends every session, see JwtUtil
        user.setResetTokenHash(null);
    }

    // The same rules as the storefront's sign-up form
    private static void checkPassword(String password) {
        if (password == null || password.length() < 8
                || password.chars().noneMatch(c -> (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'))
                || password.chars().noneMatch(c -> c >= '0' && c <= '9')) {
            throw new InvalidPasswordResetException("Use at least 8 characters, with a letter and a number.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) { // the most BCrypt accepts
            throw new InvalidPasswordResetException("That password is too long. Use at most 72 characters.");
        }
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java version has SHA-256
        }
    }
}
