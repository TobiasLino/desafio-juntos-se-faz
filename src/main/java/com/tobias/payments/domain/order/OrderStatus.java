package com.tobias.payments.domain.order;

import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus {
    CREATED,
    PAID,
    CANCELED;

    public boolean canTransitionTo(final OrderStatus next) {
        return allowedNext().contains(next);
    }

    private Set<OrderStatus> allowedNext() {
        return switch (this) {
            case CREATED -> EnumSet.of(PAID, CANCELED);
            case PAID -> EnumSet.of(CANCELED);
            case CANCELED -> EnumSet.noneOf(OrderStatus.class);
        };
    }
}
