package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.NewsletterTokenRequest;
import com.shrunity.Itfirm.DTO.request.SubscribeRequest;
import com.shrunity.Itfirm.Service.Mailer;
import com.shrunity.Itfirm.Service.SubscriptionService;
import com.shrunity.Itfirm.exception.EmailsOffException;
import com.shrunity.Itfirm.exception.InvalidNewsletterException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping("/api/newsletter")
@RequiredArgsConstructor
public class NewsletterController {

    private final SubscriptionService subscriptionService;
    private final Mailer mailer;

    /** The answer is the same whether or not the address is on the list. */
    @PostMapping("/subscribe")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void subscribe(@RequestBody SubscribeRequest request) {
        String email = request.email() == null ? "" : request.email().strip().toLowerCase(Locale.ROOT);
        // Only plain letters: MySQL finds asha@example.com when asked for asha@exämple.com
        if (email.length() > 255 || !email.matches("[!-~&&[^@,;<>\"]]+@[!-~&&[^@,;<>\"]]+\\.[!-~&&[^@,;<>\"]]{2,}")) {
            throw new InvalidNewsletterException("Enter a valid email address, like name@example.com.");
        }
        if (!mailer.isAvailable()) {
            throw new EmailsOffException("The newsletter isn't available right now. Please try again later.");
        }
        subscriptionService.subscribe(email);
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@RequestBody NewsletterTokenRequest request) {
        subscriptionService.confirm(request.token());
    }

    @PostMapping("/unsubscribe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@RequestBody NewsletterTokenRequest request) {
        subscriptionService.unsubscribe(request.token());
    }
}
