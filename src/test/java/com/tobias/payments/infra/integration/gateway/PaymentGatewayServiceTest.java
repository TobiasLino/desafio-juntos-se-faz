package com.tobias.payments.infra.integration.gateway;

import com.tobias.payments.domain.item.Item;
import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.payment.Payment;
import com.tobias.payments.domain.payment.PaymentRepository;
import com.tobias.payments.domain.payment.PaymentStatus;
import com.tobias.payments.infra.exception.PaymentGatewayException;
import com.tobias.payments.infra.integration.gateway.dto.CreatePaymentRequest;
import com.tobias.payments.infra.integration.gateway.dto.PaymentGatewayResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentGatewayServiceTest {

    @Mock
    private PaymentGatewayClient gateway;

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private PaymentGatewayService service;

    @Test
    void persistsPendingPaymentAndStoresGatewayResponse() {
        Order order = order(42L);
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gateway.createPayment(any(CreatePaymentRequest.class), eq("order-42")))
                .thenReturn(new PaymentGatewayResponse("gw_42", "pending", new BigDecimal("25.00"),
                        "BRL", "pix", "42", "sandbox", true, null, "pix-copy-code"));

        Payment payment = service.pay(order, "order-42");

        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertEquals("gw_42", payment.getGatewayId());
        assertEquals("pix-copy-code", payment.getPixCode());
        assertEquals(new BigDecimal("25.00"), payment.getAmount());
        verify(gateway).createPayment(argThat(request -> request.amount().compareTo(new BigDecimal("25.00")) == 0), eq("order-42"));
    }

    @Test
    void rejectedGatewayResponseMarksPaymentFailedBeforePropagating() {
        Order order = order(43L);
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gateway.createPayment(any(CreatePaymentRequest.class), anyString()))
                .thenThrow(new PaymentGatewayException.Rejected(422, "invalid_request"));

        assertThrows(PaymentGatewayException.Rejected.class, () -> service.pay(order, UUID.randomUUID().toString()));
        verify(paymentRepository).save(argThat(payment -> payment.getStatus() == PaymentStatus.FAILED
                && payment.getFailureReason().contains("422")));
    }

    @Test
    void approvedGatewayResponseMarksPaymentAndOrderPaid() {
        Order order = order(44L);
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gateway.createPayment(any(CreatePaymentRequest.class), anyString()))
                .thenReturn(new PaymentGatewayResponse("gw_44", "paid", new BigDecimal("25.00"),
                        "BRL", "pix", "44", "sandbox", true, null, null));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Payment payment = service.pay(order, null);

        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        assertEquals(com.tobias.payments.domain.order.OrderStatus.PAID, order.getStatus());
        assertNull(payment.getPixCode());
        verify(gateway).createPayment(any(CreatePaymentRequest.class), anyString());
    }

    @Test
    void failedGatewayResponseRemainsFailedInsteadOfDeclined() {
        Order order = order(47L);
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gateway.createPayment(any(CreatePaymentRequest.class), anyString()))
                .thenReturn(new PaymentGatewayResponse("gw_47", "failed", new BigDecimal("25.00"),
                        "BRL", "pix", "47", "staging", true, null, null));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Payment payment = service.pay(order, "key-47");

        assertEquals(PaymentStatus.FAILED, payment.getStatus());
    }

    @Test
    void invalidGatewayResponseLeavesPaymentPendingAndFails() {
        Order order = order(45L);
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gateway.createPayment(any(CreatePaymentRequest.class), anyString()))
                .thenReturn(new PaymentGatewayResponse(null, "pending", new BigDecimal("25.00"),
                        "BRL", "pix", "45", "sandbox", true, null, null));

        assertThrows(PaymentGatewayException.Transient.class, () -> service.pay(order, "key-45"));

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void transientGatewayFailurePropagatesWithoutMarkingPaymentFailed() {
        Order order = order(46L);
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gateway.createPayment(any(CreatePaymentRequest.class), anyString()))
                .thenThrow(new PaymentGatewayException.Transient(503, "unavailable"));

        assertThrows(PaymentGatewayException.Transient.class, () -> service.pay(order, "key-46"));

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void mapsProviderStatusesCaseInsensitively() {
        assertEquals(PaymentStatus.APPROVED, PaymentGatewayService.mapStatus("PAID"));
        assertEquals(PaymentStatus.PENDING, PaymentGatewayService.mapStatus(" Processing "));
        assertEquals(PaymentStatus.DECLINED, PaymentGatewayService.mapStatus("denied"));
        assertEquals(PaymentStatus.FAILED, PaymentGatewayService.mapStatus("failed"));
        assertEquals(PaymentStatus.EXPIRED, PaymentGatewayService.mapStatus("expired"));
        assertEquals(PaymentStatus.CANCELED, PaymentGatewayService.mapStatus("cancelled"));
        assertEquals(PaymentStatus.REFUNDED, PaymentGatewayService.mapStatus("refunded"));
        assertEquals(PaymentStatus.PENDING, PaymentGatewayService.mapStatus("unknown"));
        assertEquals(PaymentStatus.PENDING, PaymentGatewayService.mapStatus(null));
    }

    private static Order order(long id) {
        Order order = new Order("Ana", "ana@example.com");
        order.addItem(new Item("E-book", 1, new BigDecimal("25.00")));
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }
}
