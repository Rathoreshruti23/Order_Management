package com.shrunity.Itfirm.Service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shrunity.Itfirm.exception.PaymentServiceException;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The few calls we need from Razorpay's API. Amounts are in paise. */
@Component
public class RazorpayClient {

    public static final String CURRENCY = "INR";

    /** status is created, authorized (held but not taken), captured (taken), refunded or failed. */
    public record Payment(String id, String status, long amount, String currency,
                          @JsonProperty("amount_refunded") long amountRefunded) {
    }

    private record Order(String id) {
    }

    private record PaymentList(List<Payment> items) {
    }

    private final RestClient http;
    private final String keyId;
    private final boolean available;

    public RazorpayClient(RestClient.Builder builder,
                          @Value("${app.razorpay.key-id:}") String keyId,
                          @Value("${app.razorpay.key-secret:}") String keySecret,
                          @Value("${app.razorpay.url:https://api.razorpay.com/v1}") String url) {
        this.keyId = keyId.trim();
        this.available = !keyId.isBlank() && !keySecret.isBlank();
        if (keyId.isBlank() != keySecret.isBlank()) {
            LoggerFactory.getLogger(RazorpayClient.class)
                    .warn("Online payment is off: set both RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET.");
        }
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(5));
        timeouts.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.baseUrl(url).requestFactory(timeouts)
                .defaultHeaders(h -> h.setBasicAuth(this.keyId, keySecret.trim())).build();
    }

    public boolean isAvailable() {
        return available;
    }

    /** Public: the storefront opens the payment window with it. */
    public String keyId() {
        return keyId;
    }

    /** Returns the ID of a Razorpay order, which can be paid once. */
    public String createOrder(long amount, String receipt) {
        return call("create an order", () -> post("/orders", null,
                Map.of("amount", amount, "currency", CURRENCY, "receipt", receipt), Order.class)).id();
    }

    /** Every attempt to pay a Razorpay order, failed ones included. */
    public List<Payment> payments(String razorpayOrderId) {
        return call("list payments", () -> http.get().uri("/orders/{id}/payments", razorpayOrderId)
                .retrieve().body(PaymentList.class)).items();
    }

    public Payment payment(String paymentId) {
        return call("read a payment", () -> http.get().uri("/payments/{id}", paymentId).retrieve().body(Payment.class));
    }

    /** Takes the money of an authorized payment. */
    public Payment capture(String paymentId, long amount) {
        return call("capture a payment", () -> post("/payments/{id}/capture", paymentId,
                Map.of("amount", amount, "currency", CURRENCY), Payment.class));
    }

    public void refund(String paymentId, long amount) {
        call("refund a payment", () -> post("/payments/{id}/refund", paymentId, Map.of("amount", amount), Map.class));
    }

    private <T> T post(String path, String id, Map<String, Object> body, Class<T> type) {
        var request = id == null ? http.post().uri(path) : http.post().uri(path, id);
        return request.contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(type);
    }

    private <T> T call(String what, Supplier<T> request) {
        if (!available) { // the keys were removed after an order was placed
            throw new PaymentServiceException("Couldn't " + what + ": the Razorpay keys aren't set", null);
        }
        T answer;
        try {
            answer = request.get();
        } catch (RestClientException e) {
            throw new PaymentServiceException("Couldn't " + what, e);
        }
        if (answer == null) {
            throw new PaymentServiceException("Couldn't " + what + ": empty answer", null);
        }
        return answer;
    }
}
