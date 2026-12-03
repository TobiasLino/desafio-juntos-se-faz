package com.tobias.payments.infra.integration.gateway.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Resposta de criação de pagamento recebida do gateway")
public record PaymentGatewayResponse(
        @Schema(description = "Identificador do pagamento no gateway", example = "pay_123456")
        String id,

        @Schema(description = "Estado informado pelo gateway", example = "pending")
        String status,

        @Schema(description = "Valor do pagamento", example = "99.80")
        BigDecimal amount,

        @Schema(description = "Moeda ISO 4217", example = "BRL")
        String currency,

        @Schema(description = "Método de pagamento", example = "pix")
        String method,

        @Schema(description = "Referência da solicitação", example = "42")
        String reference,

        @Schema(description = "Ambiente do gateway", example = "sandbox")
        String environment,

        @Schema(description = "Indica se o pagamento foi simulado", example = "false")
        boolean simulated,

        @Schema(description = "Data e hora de criação fornecidas pelo gateway",
                example = "2026-01-15T10:30:00Z", format = "date-time")
        @JsonProperty("created_at")
        Instant createdAt,

        @Schema(description = "Código Pix gerado pelo gateway", example = "000201010212...")
        @JsonProperty("pix_code")
        String pixCode
) {
}
