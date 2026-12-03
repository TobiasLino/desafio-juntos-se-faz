package com.tobias.payments.domain.payment;

import java.util.EnumSet;
import java.util.Set;

public enum PaymentStatus {
    PENDING,
    APPROVED,
    DECLINED,
    EXPIRED,
    CANCELED,
    REFUNDED,
    FAILED;

    public boolean canTransitionTo(final PaymentStatus next) {
        return allowedNext().contains(next);
    }

    private Set<PaymentStatus> allowedNext() {
        return switch (this) {
            case PENDING -> EnumSet.of(APPROVED, DECLINED, EXPIRED, CANCELED, FAILED);
            case APPROVED -> EnumSet.of(REFUNDED, FAILED);
            case DECLINED, EXPIRED, CANCELED, FAILED, REFUNDED -> EnumSet.noneOf(PaymentStatus.class);
        };
    }
}
