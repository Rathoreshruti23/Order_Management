package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.NewsletterRequest;
import com.shrunity.Itfirm.DTO.response.NewslettersResponse;
import com.shrunity.Itfirm.Service.NewsletterService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/newsletters")
@RequiredArgsConstructor
public class AdminNewsletterController {

    private final NewsletterService newsletterService;

    @GetMapping
    public NewslettersResponse list() {
        return newsletterService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public NewslettersResponse.Item send(@RequestBody NewsletterRequest request) {
        return newsletterService.create(request);
    }

    /** To the signed-in admin only. */
    @PostMapping("/test")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void sendTest(Authentication authentication, @RequestBody NewsletterRequest request) {
        newsletterService.sendTest(authentication.getName(), request);
    }
}
