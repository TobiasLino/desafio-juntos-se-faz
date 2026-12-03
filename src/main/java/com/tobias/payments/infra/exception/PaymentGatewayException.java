package com.tobias.payments.infra.exception;

import lombok.Getter;

@Getter
public abstract class PaymentGatewayException extends RuntimeException {

    private final int status;
    private final String errorCode;

    protected PaymentGatewayException(int status, String errorCode) {
        super("Gateway respondeu HTTP " + status + " (" + errorCode + ")");
        this.status = status;
        this.errorCode = errorCode;
    }

    public static class Transient extends PaymentGatewayException {
        public Transient(int status, String errorCode) { super(status, errorCode); }
    }

    public static class Rejected extends PaymentGatewayException {
        public Rejected(int status, String errorCode) { super(status, errorCode); }
    }
}
