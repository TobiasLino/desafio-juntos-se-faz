package com.tobias.payments.infra.exception;

public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String key) {
        super("A chave de idempotência já foi usada para outra operação: " + key);
    }
}
