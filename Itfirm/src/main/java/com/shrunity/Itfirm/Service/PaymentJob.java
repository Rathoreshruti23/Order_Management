package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Finishes what the customer's browser didn't: finds payments made just before it was closed, cancels orders that
 * weren't paid in time, and sends refunds.
 */
@Component
@RequiredArgsConstructor
public class PaymentJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentJob.class);

    private final OrderRepository orderRepository;
    private final PaymentService paymentService;
    private final RazorpayClient razorpay;

    @Scheduled(fixedDelayString = "${app.payments.check-every:PT1M}", initialDelayString = "${app.payments.check-every:PT1M}")
    public void run() {
        if (!razorpay.isAvailable()) {
            return;
        }
        for (Long orderId : orderRepository.findDueForPaymentCheck(Instant.now(), Limit.of(100))) {
            try {
                paymentService.process(orderId);
            } catch (RuntimeException e) {
                log.error("Payment check of order {} failed. Trying again in 10 minutes.", orderId, e);
                paymentService.postpone(orderId);
            }
        }
    }
}
