package com.tobias.payments.restapi.dto.order;

import com.tobias.payments.domain.payment.Payment;
import com.tobias.payments.domain.payment.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "Pagamento associado a um pedido")
public record PaymentResponse(
    @Schema(description = "Identificador do pagamento", example = "15")
    Long id,

    @Schema(description = "Identificador do pedido", example = "42")
    Long orderId,

    @Schema(description = "Identificador atribuído pelo gateway", example = "pay_123456")
    String gatewayPaymentId,

    @Schema(description = "Provedor de pagamento", example = "JUNTOS_SE_FAZ")
    String provider,

    @Schema(description = "Método de pagamento", example = "PIX", allowableValues = {"PIX"})
    String method,

    @Schema(description = "Valor cobrado", example = "99.80")
    BigDecimal amount,

    @Schema(description = "Moeda ISO 4217", example = "BRL")
    String currency,

    @Schema(description = "Estado atual do pagamento",
            allowableValues = {"PENDING", "APPROVED", "DECLINED", "EXPIRED", "CANCELED", "REFUNDED", "FAILED"})
    PaymentStatus status,

    @Schema(description = "Estado informado pelo gateway", example = "pending")
    String gatewayStatus,

    @Schema(description = "Código Pix retornado pelo gateway", example = "000201010212...")
    String pixCode,

    @Schema(description = "Data e hora de criação em UTC", example = "2026-01-15T10:30:00Z", format = "date-time")
    Instant createdAt,

    @Schema(description = "Data e hora da última atualização em UTC", example = "2026-01-15T10:30:00Z", format = "date-time")
    Instant updatedAt) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getOrder().getId(), payment.getGatewayId(),
                payment.getProvider(), payment.getMethod().name(), payment.getAmount(), payment.getCurrency(),
                payment.getStatus(), payment.getGatewayStatus(), payment.getPixCode(),
                payment.getCreatedAt(), payment.getUpdatedAt());
    }
}
