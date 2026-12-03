package com.tobias.payments.restapi.dto.webhook;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Evento enviado pelo gateway para atualizar um pagamento")
public record PaymentWebhookRequest(
        @Schema(description = "Identificador único do evento; também aceita eventId", example = "evt_123",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("event_id")
        @JsonAlias("eventId")
        @NotBlank
        @Size(max = 120)
        String eventId,

        @Schema(description = "Identificador do pagamento no gateway; também aceita paymentId ou id",
                example = "pay_123456", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("payment_id")
        @JsonAlias({"paymentId", "id"})
        @NotBlank @Size(max = 100)
        String paymentId,

        @Schema(description = "Estado do pagamento informado pelo gateway", example = "approved",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Size(max = 80)
        String status,

        @Schema(description = "Tipo do evento", example = "payment.status.updated")
        @Size(max = 80)
        String type,

        @Schema(description = "Referência externa associada ao pagamento", example = "42")
        @Size(max = 100)
        String reference) {
}
