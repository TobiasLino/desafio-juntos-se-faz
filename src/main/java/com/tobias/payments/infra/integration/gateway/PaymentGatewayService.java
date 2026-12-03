package com.tobias.payments.infra.integration.gateway;

import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.domain.payment.Payment;
import com.tobias.payments.domain.payment.PaymentFactory;
import com.tobias.payments.domain.payment.PaymentRepository;
import com.tobias.payments.domain.payment.PaymentStatus;
import com.tobias.payments.infra.exception.PaymentGatewayException;
import com.tobias.payments.infra.integration.gateway.dto.CreatePaymentRequest;
import com.tobias.payments.infra.integration.gateway.dto.PaymentGatewayResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentGatewayService {

    private final PaymentGatewayClient gateway;
    private final PaymentRepository paymentRepository;

    @Transactional(noRollbackFor = {PaymentGatewayException.class, ResourceAccessException.class})
    public Payment pay(Order order, String idempotencyKey) {
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? UUID.randomUUID().toString() : idempotencyKey.trim();
        Payment payment = PaymentFactory.getPendingPixPayment(order, order.getTotalAmount(), key);
        payment = paymentRepository.saveAndFlush(payment);

        try {
            PaymentGatewayResponse response = gateway.createPayment(
                    new CreatePaymentRequest(payment.getAmount(), payment.getCurrency(), "pix",
                            order.getId().toString(), "Pedido " + order.getId()), key);
            if (response == null || response.id() == null) {
                throw new PaymentGatewayException.Transient(502, "invalid_gateway_response");
            }
            payment.setGatewayId(response.id());
            payment.setGatewayStatus(response.status());
            payment.setPixCode(response.pixCode());
            PaymentStatus status = mapStatus(response.status());
            if (status != payment.getStatus()) payment.updateStatus(status);
            if (status == PaymentStatus.APPROVED) order.updateStatus(OrderStatus.PAID);
            payment.setUpdatedAt(Instant.now());
            return paymentRepository.save(payment);
        } catch (PaymentGatewayException.Rejected rejected) {
            payment.updateStatus(PaymentStatus.FAILED);
            payment.setFailureReason(rejected.getMessage());
            paymentRepository.save(payment);
            throw rejected;
        }
    }

    public static PaymentStatus mapStatus(String gatewayStatus) {
        if (gatewayStatus == null) return PaymentStatus.PENDING;
        return switch (gatewayStatus.trim().toLowerCase(Locale.ROOT)) {
            case "approved", "paid", "success", "succeeded" -> PaymentStatus.APPROVED;
            case "declined", "denied", "rejected" -> PaymentStatus.DECLINED;
            case "failed" -> PaymentStatus.FAILED;
            case "expired" -> PaymentStatus.EXPIRED;
            case "canceled", "cancelled" -> PaymentStatus.CANCELED;
            case "refunded" -> PaymentStatus.REFUNDED;
            case "pending", "processing", "created", "waiting" -> PaymentStatus.PENDING;
            default -> PaymentStatus.PENDING;
        };
    }
}
