package com.shrunity.Itfirm.Service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends newsletters in the background. One that was interrupted continues where it stopped. */
@Component
@RequiredArgsConstructor
public class NewsletterJob {

    private final NewsletterService newsletterService;

    @Scheduled(fixedDelayString = "${app.newsletter.check-every:PT1M}", initialDelayString = "${app.newsletter.check-every:PT1M}")
    public void run() {
        newsletterService.sendWaiting();
    }
}
