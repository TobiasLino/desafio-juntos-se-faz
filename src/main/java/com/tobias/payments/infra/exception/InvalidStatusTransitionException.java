package com.tobias.payments.infra.exception;

import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.domain.payment.PaymentStatus;

public class InvalidStatusTransitionException extends RuntimeException {

    public InvalidStatusTransitionException(final OrderStatus from, final OrderStatus to) {
        super("Transição de status do pedido inválida: " + from + " → " + to);
    }

    public InvalidStatusTransitionException(final PaymentStatus from, final PaymentStatus to) {
        super("Transição de status do pagamento inválida: " + from + " → " + to);
    }
}
