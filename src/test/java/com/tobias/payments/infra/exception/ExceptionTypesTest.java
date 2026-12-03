package com.tobias.payments.infra.exception;

import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.domain.payment.PaymentStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExceptionTypesTest {

    @Test
    void fieldViolationExposesRecordComponentsAndValueSemantics() {
        FieldViolation violation = new FieldViolation("email", "formato inválido");
        FieldViolation equivalent = new FieldViolation("email", "formato inválido");

        assertEquals("email", violation.field());
        assertEquals("formato inválido", violation.message());
        assertEquals(equivalent, violation);
        assertEquals(equivalent.hashCode(), violation.hashCode());
        assertTrue(violation.toString().contains("email"));
    }

    @Test
    void createsIdempotencyConflictMessage() {
        var exception = new IdempotencyConflictException("key-42");

        assertEquals("A chave de idempotência já foi usada para outra operação: key-42",
                exception.getMessage());
    }

    @Test
    void createsOrderAndPaymentStatusTransitionMessages() {
        var orderException = new InvalidStatusTransitionException(OrderStatus.CANCELED, OrderStatus.PAID);
        var paymentException = new InvalidStatusTransitionException(PaymentStatus.DECLINED, PaymentStatus.APPROVED);

        assertEquals("Transição de status do pedido inválida: CANCELED → PAID", orderException.getMessage());
        assertEquals("Transição de status do pagamento inválida: DECLINED → APPROVED",
                paymentException.getMessage());
    }

    @Test
    void createsNotFoundExceptionMessages() {
        assertEquals("Pedido 42 não encontrado", new OrderNotFoundException(42L).getMessage());
        assertEquals("Pagamento gateway-42 não encontrado",
                new PaymentNotFoundException("gateway-42").getMessage());
        assertEquals("Usuário 42 não encontrado", new UserNotFoundException(42L).getMessage());
        assertEquals("usuário ausente", new UserNotFoundException("usuário ausente").getMessage());
    }

    @Test
    void createsAlreadyRegisteredExceptionWithSuppliedMessage() {
        assertEquals("e-mail já cadastrado",
                new UserAlreadyRegisteredException("e-mail já cadastrado").getMessage());
    }

    @Test
    void exposesGatewayStatusAndErrorCodeForBothFailureKinds() {
        PaymentGatewayException rejected = new PaymentGatewayException.Rejected(422, "invalid_request");
        PaymentGatewayException transientFailure = new PaymentGatewayException.Transient(503, "unavailable");

        assertGatewayException(rejected, 422, "invalid_request");
        assertGatewayException(transientFailure, 503, "unavailable");
    }

    private static void assertGatewayException(
            PaymentGatewayException exception, int status, String errorCode) {
        assertEquals(status, exception.getStatus());
        assertEquals(errorCode, exception.getErrorCode());
        assertEquals("Gateway respondeu HTTP " + status + " (" + errorCode + ")", exception.getMessage());
    }
}
