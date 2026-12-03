package com.tobias.payments.infra.exception;

public record FieldViolation(String field, String message) {
}
