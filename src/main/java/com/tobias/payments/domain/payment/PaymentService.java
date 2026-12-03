package com.tobias.payments.domain.payment;

import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.domain.order.OrderService;
import com.tobias.payments.infra.exception.IdempotencyConflictException;
import com.tobias.payments.infra.exception.InvalidStatusTransitionException;
import com.tobias.payments.infra.exception.PaymentGatewayException;
import com.tobias.payments.infra.exception.PaymentNotFoundException;
import com.tobias.payments.infra.integration.gateway.PaymentGatewayService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository repository;
    private final OrderService orderService;
    private final PaymentGatewayService gatewayService;

    @Transactional(noRollbackFor = {PaymentGatewayException.class, ResourceAccessException.class})
    public Payment createForOrder(Long orderId, String idempotencyKey, String ownerEmail, boolean operator) {
        Order order = orderService.findById(orderId, ownerEmail, operator);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = repository.findByIdempotencyKey(idempotencyKey.trim());
            if (existing.isPresent()) {
                if (!existing.get().getOrder().getId().equals(orderId)) {
                    throw new IdempotencyConflictException(idempotencyKey);
                }
                return existing.get();
            }
        }
        if (order.getStatus() != OrderStatus.CREATED) {
            throw new InvalidStatusTransitionException(order.getStatus(), OrderStatus.PAID);
        }
        return gatewayService.pay(order, idempotencyKey);
    }

    @Transactional(readOnly = true)
    public Payment findLatestByOrder(Long orderId, String ownerEmail, boolean operator) {
        orderService.findById(orderId, ownerEmail, operator);
        return repository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new PaymentNotFoundException("do pedido " + orderId));
    }
}
