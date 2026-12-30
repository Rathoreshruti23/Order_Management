package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.StylistRequest;
import com.shrunity.Itfirm.DTO.response.StylistResponse;
import com.shrunity.Itfirm.Service.StylistService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

/** Luna, the storefront's AI stylist. Open to everyone. */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class StylistController {

    private final StylistService stylistService;

    @PostMapping("/recommendations")
    public StylistResponse recommend(Principal customer, HttpServletRequest http, @Valid @RequestBody StylistRequest request) {
        return stylistService.recommend(customer != null ? customer.getName() : http.getRemoteAddr(), request);
    }
}
