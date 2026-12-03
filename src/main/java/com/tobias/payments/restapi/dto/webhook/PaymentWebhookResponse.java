package com.tobias.payments.restapi.dto.webhook;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Resultado do processamento da notificação de pagamento")
public record PaymentWebhookResponse(
        @Schema(description = "Indica que a notificação foi aceita", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean accepted,

        @Schema(description = "Indica que o identificador do evento já havia sido processado", example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean duplicate,

        @Schema(description = "Resultado do processamento", example = "Evento processado",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String message) {
}
