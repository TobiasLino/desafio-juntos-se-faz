package com.tobias.payments.domain.payment;

import com.tobias.payments.domain.item.Item;
import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.order.OrderService;
import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.infra.exception.IdempotencyConflictException;
import com.tobias.payments.infra.exception.InvalidStatusTransitionException;
import com.tobias.payments.infra.exception.OrderNotFoundException;
import com.tobias.payments.infra.exception.PaymentNotFoundException;
import com.tobias.payments.infra.integration.gateway.PaymentGatewayService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private OrderService orderService;
    @Mock
    private PaymentGatewayService gatewayService;
    @InjectMocks
    private PaymentService service;

    @Test
    void createsPaymentForOpenOrder() {
        Order order = order(42L, OrderStatus.CREATED);
        Payment payment = Payment.builder().order(order).status(PaymentStatus.PENDING).build();
        when(orderService.findById(42L, "ana@example.com", false)).thenReturn(order);
        when(paymentRepository.findByIdempotencyKey("key-42")).thenReturn(Optional.empty());
        when(gatewayService.pay(order, " key-42 ")).thenReturn(payment);

        assertSame(payment, service.createForOrder(42L, " key-42 ", "ana@example.com", false));

        verify(gatewayService).pay(order, " key-42 ");
    }

    @Test
    void createsPaymentWithoutLookingUpBlankIdempotencyKey() {
        Order order = order(42L, OrderStatus.CREATED);
        when(orderService.findById(42L, "ana@example.com", false)).thenReturn(order);

        service.createForOrder(42L, "  ", "ana@example.com", false);

        verifyNoInteractions(paymentRepository);
        verify(gatewayService).pay(order, "  ");
    }

    @Test
    void returnsExistingPaymentForSameOrderAndKey() {
        Order order = order(42L, OrderStatus.CREATED);
        Payment existing = Payment.builder().order(order).status(PaymentStatus.PENDING).build();
        when(orderService.findById(42L, "ana@example.com", false)).thenReturn(order);
        when(paymentRepository.findByIdempotencyKey("key-42")).thenReturn(Optional.of(existing));

        assertSame(existing, service.createForOrder(42L, "key-42", "ana@example.com", false));

        verifyNoInteractions(gatewayService);
    }

    @Test
    void rejectsIdempotencyKeyUsedByAnotherOrder() {
        Order currentOrder = order(42L, OrderStatus.CREATED);
        Order otherOrder = order(43L, OrderStatus.CREATED);
        Payment existing = Payment.builder().order(otherOrder).status(PaymentStatus.PENDING).build();
        when(orderService.findById(42L, "ana@example.com", false)).thenReturn(currentOrder);
        when(paymentRepository.findByIdempotencyKey("key-42")).thenReturn(Optional.of(existing));

        assertThrows(IdempotencyConflictException.class,
                () -> service.createForOrder(42L, "key-42", "ana@example.com", false));

        verifyNoInteractions(gatewayService);
    }

    @Test
    void rejectsPaymentForNonOpenOrder() {
        Order order = order(42L, OrderStatus.PAID);
        when(orderService.findById(42L, "ana@example.com", false)).thenReturn(order);
        when(paymentRepository.findByIdempotencyKey("key-42")).thenReturn(Optional.empty());

        assertThrows(InvalidStatusTransitionException.class,
                () -> service.createForOrder(42L, "key-42", "ana@example.com", false));

        verifyNoInteractions(gatewayService);
    }

    @Test
    void throwsWhenOrderDoesNotExist() {
        when(orderService.findById(42L, "ana@example.com", false))
                .thenThrow(new OrderNotFoundException(42L));

        assertThrows(OrderNotFoundException.class,
                () -> service.createForOrder(42L, null, "ana@example.com", false));

        verifyNoInteractions(paymentRepository, gatewayService);
    }

    @Test
    void findsLatestPaymentForExistingOrder() {
        Payment payment = Payment.builder().status(PaymentStatus.PENDING).build();
        when(orderService.findById(42L, "ana@example.com", false))
                .thenReturn(new Order("Ana", "ana@example.com"));
        when(paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(42L)).thenReturn(Optional.of(payment));

        assertSame(payment, service.findLatestByOrder(42L, "ana@example.com", false));
    }

    @Test
    void throwsWhenOrderForLatestPaymentDoesNotExist() {
        when(orderService.findById(42L, "ana@example.com", false))
                .thenThrow(new OrderNotFoundException(42L));

        assertThrows(OrderNotFoundException.class,
                () -> service.findLatestByOrder(42L, "ana@example.com", false));

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void throwsWhenOrderHasNoPayments() {
        when(orderService.findById(42L, "ana@example.com", false))
                .thenReturn(new Order("Ana", "ana@example.com"));
        when(paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(42L)).thenReturn(Optional.empty());

        assertThrows(PaymentNotFoundException.class,
                () -> service.findLatestByOrder(42L, "ana@example.com", false));
    }

    private static Order order(long id, OrderStatus status) {
        Order order = new Order("Ana", "ana@example.com");
        order.addItem(new Item("Item", 1, new BigDecimal("10.00")));
        order.setStatus(status);
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }
}
