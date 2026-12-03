package com.tobias.payments.restapi.controller;

import com.tobias.payments.domain.payment.event.PaymentWebhookService;
import com.tobias.payments.restapi.dto.webhook.PaymentWebhookRequest;
import com.tobias.payments.restapi.dto.webhook.PaymentWebhookResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Webhooks", description = "Notificações de alteração de estado de pagamentos pelo gateway")
@SecurityRequirements
@RestController
@RequestMapping("/webhooks/payments")
@RequiredArgsConstructor
public class PaymentWebhookController {

    private final PaymentWebhookService webhookService;

    @Operation(summary = "Recebe uma notificação de pagamento do gateway",
            description = "Não requer JWT; valida o segredo compartilhado no cabeçalho X-Webhook-Secret. "
                    + "Reenvios do mesmo event_id são aceitos sem reaplicar a alteração.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Evento processado ou reconhecido como duplicado",
                    content = @Content(schema = @Schema(implementation = PaymentWebhookResponse.class))),
            @ApiResponse(responseCode = "400", description = "Evento inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente ou inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Segredo do webhook inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "500", description = "Erro ao localizar ou processar o pagamento",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/juntos-se-faz")
    public ResponseEntity<PaymentWebhookResponse> receive(
            @Parameter(description = "Segredo compartilhado configurado para validar o webhook",
                    required = true, example = "segredo-configurado")
            @RequestHeader(value = "X-Webhook-Secret", required = false)
            String secret,
            @Valid
            @RequestBody
            PaymentWebhookRequest request) {
        boolean duplicate = webhookService.process(secret, request);
        return ResponseEntity.ok(new PaymentWebhookResponse(true, duplicate,
                duplicate ? "Evento já processado" : "Evento processado"));
    }
}
