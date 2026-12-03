package com.tobias.payments.infra.integration.gateway.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Solicitação de criação de pagamento enviada ao gateway")
public record CreatePaymentRequest(
        @Schema(description = "Valor a cobrar", example = "99.80")
        BigDecimal amount,

        @Schema(description = "Moeda ISO 4217", example = "BRL")
        String currency,

        @Schema(description = "Método de pagamento", example = "pix")
        String method,

        @Schema(description = "Referência do pedido no sistema de origem", example = "42")
        String reference,

        @Schema(description = "Descrição apresentada pelo gateway", example = "Pedido 42")
        String description) {
}
