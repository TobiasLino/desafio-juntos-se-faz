package com.tobias.payments.domain.payment.event;

import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.order.OrderRepository;
import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.domain.payment.Payment;
import com.tobias.payments.domain.payment.PaymentRepository;
import com.tobias.payments.domain.payment.PaymentStatus;
import com.tobias.payments.infra.exception.OrderNotFoundException;
import com.tobias.payments.infra.exception.PaymentNotFoundException;
import com.tobias.payments.infra.integration.gateway.PaymentGatewayProperties;
import com.tobias.payments.infra.integration.gateway.PaymentGatewayService;
import com.tobias.payments.restapi.dto.webhook.PaymentWebhookRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentWebhookService {


    private final PaymentGatewayProperties properties;
    private final PaymentEventRepository eventRepository;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;

    @Transactional
    public boolean process(String suppliedSecret, PaymentWebhookRequest event) {
        String expected = properties.webhookSecret();
        if (expected == null || expected.isBlank() || suppliedSecret == null
                || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                suppliedSecret.getBytes(StandardCharsets.UTF_8))) {
            throw new AccessDeniedException("Segredo de webhook inválido");
        }
        if (eventRepository.existsByProviderEventId(event.eventId())) return true;

        Optional<Payment> match = paymentRepository.findByGatewayId(event.paymentId());
        if (match.isEmpty() && event.reference() != null) {
            try {
                Long orderId = Long.valueOf(event.reference());
                match = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId);
            } catch (NumberFormatException ignored) {
                // Uma referência externa não numérica não pode ser usada como ID de pedido local.
            }
        }
        Payment payment = match.orElseThrow(() -> new PaymentNotFoundException(event.paymentId()));
        PaymentStatus newStatus = PaymentGatewayService.mapStatus(event.status());
        PaymentStatus previous = payment.getStatus();
        if (previous != newStatus) payment.updateStatus(newStatus);
        payment.setGatewayStatus(event.status());
        paymentRepository.save(payment);

        if (newStatus == PaymentStatus.APPROVED) {
            Order order = orderRepository.findById(payment.getOrder().getId())
                    .orElseThrow(() -> new OrderNotFoundException(payment.getOrder().getId()));
            if (order.getStatus() == OrderStatus.CREATED) {
                order.updateStatus(OrderStatus.PAID);
                orderRepository.save(order);
            }
        }
        eventRepository.save(new PaymentEvent(payment, event.eventId(),
                event.type() == null ? "payment.status.updated" : event.type(),
                previous.name(), newStatus.name(), "WEBHOOK", event.status()));
        return false;
    }
}
