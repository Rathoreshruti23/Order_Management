package com.shrunity.Itfirm.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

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
     * Returns whether the mail server took it.
     */
    public boolean send(String to, String subject, String text) {
        if (!isAvailable()) {
            return false;
        }
        if (!canSend()) {
            log.info("No mail server is set. Email to {}: {}\n{}", to, subject, text);
            return true;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
            return true;
        } catch (MailException e) {
            log.error("Couldn't send the email \"{}\"", subject, e);
            return false;
        }
    }
}
