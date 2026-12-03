package com.tobias.payments.infra.integration.gateway;

import com.tobias.payments.infra.integration.gateway.dto.CreatePaymentRequest;
import com.tobias.payments.infra.integration.gateway.dto.PaymentGatewayResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class PaymentGatewayClient {

    private final RestClient restClient;

    public PaymentGatewayClient(RestClient paymentGatewayRestClient) {
        this.restClient = paymentGatewayRestClient;
    }

    @CircuitBreaker(name = "paymentGateway")
    public PaymentGatewayResponse createPayment(CreatePaymentRequest request, String key) {
        return restClient.post()
                .uri("/payments")
                .header("Idempotency-Key", key)
                .body(request)
                .retrieve()
                .body(PaymentGatewayResponse.class);
    }

    @Retry(name = "paymentGateway")
    @CircuitBreaker(name = "paymentGateway")
    public PaymentGatewayResponse getPayment(String paymentId) {
        return restClient.get()
                .uri("/payments/{id}", paymentId)
                .retrieve()
                .body(PaymentGatewayResponse.class);
    }

    @CircuitBreaker(name = "paymentGateway")
    public PaymentGatewayResponse cancelPayment(String paymentId, String reason) {
        return postAction(paymentId, "cancel", reason);
    }

    @CircuitBreaker(name = "paymentGateway")
    public PaymentGatewayResponse refundPayment(String paymentId, String reason) {
        return postAction(paymentId, "refund", reason);
    }

    private PaymentGatewayResponse postAction(String paymentId, String action, String reason) {
        return restClient.post()
                .uri("/payments/{id}/{action}", paymentId, action)
                .body(reason == null ? Map.of() : Map.of("reason", reason))
                .retrieve()
                .body(PaymentGatewayResponse.class);
    }
}
