package com.tobias.payments.infra.exception;

public class OrderNotFoundException extends RuntimeException {
    public OrderNotFoundException(Long id) {
        super("Pedido " + id + " não encontrado");
    }
}
