package com.tobias.payments.domain.payment.event;

import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.order.OrderRepository;
import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.domain.payment.Payment;
import com.tobias.payments.domain.payment.PaymentRepository;
import com.tobias.payments.domain.payment.PaymentStatus;
import com.tobias.payments.infra.exception.PaymentNotFoundException;
import com.tobias.payments.infra.integration.gateway.PaymentGatewayProperties;
import com.tobias.payments.restapi.dto.webhook.PaymentWebhookRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentWebhookServiceTest {

    private final PaymentGatewayProperties properties =
            new PaymentGatewayProperties("http://gateway", "token", null, null, "shared-secret");
    private final PaymentEventRepository eventRepository = mock(PaymentEventRepository.class);
    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final OrderRepository orderRepository = mock(OrderRepository.class);
    private final PaymentWebhookService service =
            new PaymentWebhookService(properties, eventRepository, paymentRepository, orderRepository);

    @Test
    void rejectsMissingOrIncorrectSecret() {
        PaymentWebhookRequest event = event("event-1", "payment-1", "pending", null, null);

        assertThrows(AccessDeniedException.class, () -> service.process(null, event));
        assertThrows(AccessDeniedException.class, () -> service.process("wrong-secret", event));

        verifyNoInteractions(eventRepository, paymentRepository, orderRepository);
    }

    @Test
    void rejectsEventsWhenNoWebhookSecretIsConfigured() {
        PaymentWebhookPropertiesFixture fixture = new PaymentWebhookPropertiesFixture();
        PaymentWebhookService unconfigured = new PaymentWebhookService(
                new PaymentGatewayProperties("http://gateway", "token", null, null, ""),
                fixture.events, fixture.payments, fixture.orders);

        assertThrows(AccessDeniedException.class,
                () -> unconfigured.process("any-secret", event("event-1", "payment-1", "pending", null, null)));

        verifyNoInteractions(fixture.events, fixture.payments, fixture.orders);
    }

    @Test
    void returnsDuplicateWithoutLookingUpOrUpdatingPayment() {
        when(eventRepository.existsByProviderEventId("event-1")).thenReturn(true);

        assertTrue(service.process("shared-secret",
                event("event-1", "payment-1", "pending", null, null)));

        verifyNoInteractions(paymentRepository, orderRepository);
        verify(eventRepository).existsByProviderEventId("event-1");
        verifyNoMoreInteractions(eventRepository);
    }

    @Test
    void approvesPaymentAndOrderAndStoresEvent() {
        Order order = order(42L, OrderStatus.CREATED);
        Payment payment = payment(order, "payment-1", PaymentStatus.PENDING);
        when(eventRepository.existsByProviderEventId("event-1")).thenReturn(false);
        when(paymentRepository.findByGatewayId("payment-1")).thenReturn(Optional.of(payment));
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        assertFalse(service.process("shared-secret",
                event("event-1", "payment-1", "approved", null, null)));

        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        assertEquals(OrderStatus.PAID, order.getStatus());
        verify(paymentRepository).save(payment);
        verify(orderRepository).save(order);
        verify(eventRepository).save(argThat(savedEvent ->
                savedEvent.getProviderEventId().equals("event-1")
                        && savedEvent.getEventType().equals("payment.status.updated")
                        && savedEvent.getPreviousStatus().equals("PENDING")
                        && savedEvent.getNewStatus().equals("APPROVED")
                        && savedEvent.getSource().equals("WEBHOOK")));
    }

    @Test
    void findsPaymentByNumericReferenceWhenGatewayIdDoesNotMatch() {
        Order order = order(42L, OrderStatus.CREATED);
        Payment payment = payment(order, "different-gateway-id", PaymentStatus.PENDING);
        when(eventRepository.existsByProviderEventId("event-2")).thenReturn(false);
        when(paymentRepository.findByGatewayId("payment-1")).thenReturn(Optional.empty());
        when(paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(42L)).thenReturn(Optional.of(payment));
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        assertFalse(service.process("shared-secret",
                event("event-2", "payment-1", "paid", "payment.approved", "42")));

        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        verify(orderRepository).save(order);
        verify(eventRepository).save(argThat(savedEvent -> savedEvent.getEventType().equals("payment.approved")));
    }

    @Test
    void recordsNonApprovalWithoutChangingOrder() {
        Order order = order(42L, OrderStatus.CREATED);
        Payment payment = payment(order, "payment-1", PaymentStatus.PENDING);
        when(eventRepository.existsByProviderEventId("event-3")).thenReturn(false);
        when(paymentRepository.findByGatewayId("payment-1")).thenReturn(Optional.of(payment));

        assertFalse(service.process("shared-secret",
                event("event-3", "payment-1", "declined", "payment.declined", null)));

        assertEquals(PaymentStatus.DECLINED, payment.getStatus());
        verifyNoInteractions(orderRepository);
        verify(paymentRepository).save(payment);
        verify(eventRepository).save(any(PaymentEvent.class));
    }

    @Test
    void leavesAlreadyPaidOrderUnchangedWhenApprovalArrives() {
        Order order = order(42L, OrderStatus.PAID);
        Payment payment = payment(order, "payment-1", PaymentStatus.PENDING);
        when(eventRepository.existsByProviderEventId("event-4")).thenReturn(false);
        when(paymentRepository.findByGatewayId("payment-1")).thenReturn(Optional.of(payment));
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        service.process("shared-secret", event("event-4", "payment-1", "approved", null, null));

        verify(orderRepository, never()).save(any());
    }

    @Test
    void ignoresUnchangedPaymentStatus() {
        Payment payment = payment(order(42L, OrderStatus.CREATED), "payment-1", PaymentStatus.PENDING);
        when(eventRepository.existsByProviderEventId("event-5")).thenReturn(false);
        when(paymentRepository.findByGatewayId("payment-1")).thenReturn(Optional.of(payment));

        service.process("shared-secret", event("event-5", "payment-1", "processing", null, null));

        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertEquals("processing", payment.getGatewayStatus());
        verify(paymentRepository).save(payment);
        verify(eventRepository).save(any(PaymentEvent.class));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void throwsWhenPaymentCannotBeFoundByIdOrReference() {
        when(eventRepository.existsByProviderEventId("event-6")).thenReturn(false);
        when(paymentRepository.findByGatewayId("missing")).thenReturn(Optional.empty());

        assertThrows(PaymentNotFoundException.class,
                () -> service.process("shared-secret",
                        event("event-6", "missing", "approved", null, "not-a-number")));

        verify(paymentRepository, never()).save(any());
        verify(eventRepository, never()).save(any());
    }

    private static PaymentWebhookRequest event(
            String eventId, String paymentId, String status, String type, String reference) {
        return new PaymentWebhookRequest(eventId, paymentId, status, type, reference);
    }

    private static Order order(long id, OrderStatus status) {
        Order order = new Order("Ana", "ana@example.com");
        order.setStatus(status);
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }

    private static Payment payment(Order order, String gatewayId, PaymentStatus status) {
        return Payment.builder().order(order).gatewayId(gatewayId).status(status).build();
    }

    private static class PaymentWebhookPropertiesFixture {
        private final PaymentEventRepository events = mock(PaymentEventRepository.class);
        private final PaymentRepository payments = mock(PaymentRepository.class);
        private final OrderRepository orders = mock(OrderRepository.class);
    }
}
