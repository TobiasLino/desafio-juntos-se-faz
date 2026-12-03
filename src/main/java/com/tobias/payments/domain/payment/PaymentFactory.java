package com.tobias.payments.domain.payment;

import com.tobias.payments.domain.order.Order;

import java.math.BigDecimal;
import java.time.Instant;

public class PaymentFactory {

    public static Payment getPendingPixPayment(final Order order, final BigDecimal amount, final String idempotencyKey) {
        Instant now = Instant.now();
        return Payment.builder()
                .order(order)
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .provider("JUNTOSEFAZ")
                .method(PaymentMethod.PIX)
                .currency("BRL")
                .idempotencyKey(idempotencyKey)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
