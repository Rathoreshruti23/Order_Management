package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.OrderRequest;
import com.shrunity.Itfirm.DTO.request.ReturnRequest;
import com.shrunity.Itfirm.DTO.request.UpiIdRequest;
import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.DTO.response.PaymentStart;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.OrderService;
import com.shrunity.Itfirm.Service.PaymentService;
import com.shrunity.Itfirm.Service.ReturnService;
import com.shrunity.Itfirm.entity.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The signed-in user's own orders. */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final ReturnService returnService;
    private final UserRepository userRepository;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse place(Authentication authentication, @Valid @RequestBody OrderRequest request) {
        return orderService.place(currentUser(authentication), request);
    }

    @GetMapping
    public List<OrderResponse> list(Authentication authentication) {
        return orderService.list(currentUser(authentication));
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(Authentication authentication, @PathVariable Long id) {
        return orderService.cancel(currentUser(authentication), id);
    }

    /** COD, and ONLINE if it is set up. */
    @GetMapping("/payment-methods")
    public List<String> paymentMethods() {
        return orderService.paymentMethods();
    }

    /** For an order that is awaiting payment. */
    @PostMapping("/{id}/pay")
    public PaymentStart pay(Authentication authentication, @PathVariable Long id) {
        return paymentService.start(currentUser(authentication), id);
    }

    /** For an order that was delivered in the last 7 days. */
    @PostMapping("/{id}/return")
    public OrderResponse requestReturn(Authentication authentication, @PathVariable Long id,
                                       @Valid @RequestBody ReturnRequest request) {
        return returnService.request(currentUser(authentication), id, request);
    }

    /** Until the refund of an order paid in cash is sent. */
    @PutMapping("/{id}/return/upi")
    public OrderResponse changeUpiId(Authentication authentication, @PathVariable Long id,
                                     @RequestBody UpiIdRequest request) {
        return returnService.changeUpiId(currentUser(authentication), id, request.upiId());
    }

    /** After the payment window closes. */
    @PostMapping("/{id}/check-payment")
    public OrderResponse checkPayment(Authentication authentication, @PathVariable Long id) {
        return paymentService.check(currentUser(authentication), id);
    }

    private User currentUser(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName()).orElseThrow();
    }
}
