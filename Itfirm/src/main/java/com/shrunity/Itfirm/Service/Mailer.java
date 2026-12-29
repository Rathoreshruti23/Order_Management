package com.shrunity.Itfirm.Service;

import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;

/** Sends plain text emails. Without a mail server they are printed in the console in dev, and dropped elsewhere. */
@Component
public class Mailer {

    private static final Logger log = LoggerFactory.getLogger(Mailer.class);

    private final JavaMailSender mailSender; // null when no mail server is set
    private final String from;
    private final String storefrontUrl;
    private final boolean logInstead;

    public Mailer(ObjectProvider<JavaMailSender> mailSender,
                  @Value("${app.mail.from:}") String from,
                  @Value("${app.storefront-url:}") String storefrontUrl,
                  @Value("${app.mail.log-instead:false}") boolean logInstead) {
        JavaMailSender sender = mailSender.getIfAvailable();
        // An empty SPRING_MAIL_HOST counts as not set
        this.mailSender = sender instanceof JavaMailSenderImpl impl && !StringUtils.hasText(impl.getHost()) ? null : sender;
        this.from = from.trim();
        this.storefrontUrl = storefrontUrl.trim().replaceAll("/+$", "");
        this.logInstead = logInstead;
        if (!isAvailable()) {
            log.warn("Emails are off, so password reset, order emails and the newsletter won't work: "
                    + "set SPRING_MAIL_HOST, MAIL_FROM and STOREFRONT_URL to turn them on.");
        }
    }

    public boolean isAvailable() {
        return !storefrontUrl.isEmpty() && (canSend() || logInstead);
    }

    private boolean canSend() {
        return mailSender != null && !from.isEmpty();
    }

    /** UNCLEAR: the connection broke or timed out while sending, so it may have arrived. */
    public enum Result { SENT, FAILED, UNCLEAR }

    /** A link to a page of the storefront; path starts with a slash. */
    public String link(String path) {
        return storefrontUrl + path;
    }

    @Async
    public void sendInBackground(String to, String subject, String text) {
        send(to, subject, text);
    }

    /**
     * Waits for the mail server, so call it in the background. Failures are logged, not thrown or retried.
     */
    public Result send(String to, String subject, String text) {
        if (!isAvailable()) {
            return Result.FAILED;
        }
        if (!canSend()) {
            log.info("No mail server is set. Email to {}: {}\n{}", to, subject, text);
            return Result.SENT;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
            return Result.SENT;
        } catch (MailException e) {
            log.error("Couldn't send the email \"{}\"", subject, e);
            return resultOf(e);
        }
    }

    private static Result resultOf(MailException e) {
        if (!(e instanceof MailSendException sending)) {
            return Result.FAILED;
        }
        if (sending.getFailedMessages().isEmpty() && sending.getCause() != null) {
            return Result.SENT; // only disconnecting failed
        }
        return sending.getFailedMessages().values().stream()
                // The same exception as the cause means that it couldn't connect
                .anyMatch(failure -> failure != sending.getCause() && hasNoAnswer(failure)) ? Result.UNCLEAR : Result.FAILED;
    }

    private static boolean hasNoAnswer(Exception e) {
        return NestedExceptionUtils.getMostSpecificCause(e) instanceof IOException // timed out
                || e instanceof SMTPSendFailedException failed && failed.getReturnCode() == -1; // disconnected
    }
}
