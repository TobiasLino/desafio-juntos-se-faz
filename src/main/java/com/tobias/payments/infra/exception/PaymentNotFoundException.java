package com.tobias.payments.infra.exception;

public class PaymentNotFoundException extends RuntimeException {
    public PaymentNotFoundException(String id) {
        super("Pagamento " + id + " não encontrado");
    }
}
