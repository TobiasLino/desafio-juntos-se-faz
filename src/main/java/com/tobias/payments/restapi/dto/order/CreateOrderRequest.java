package com.tobias.payments.restapi.dto.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Dados necessários para criar um pedido")
public record CreateOrderRequest(
        @Schema(description = "Nome do cliente", example = "Maria Silva",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 120)
        String customerName,

        @Schema(description = "E-mail do cliente", example = "maria@email.com",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Email
        @Size(max = 254)
        String customerEmail,

        @Schema(description = "Itens do pedido; deve conter pelo menos um item",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty
        List<@Valid OrderItemRequest> items) {
}
