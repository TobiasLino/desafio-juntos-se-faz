package com.tobias.payments.restapi.dto.order;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Item informado na criação de um pedido")
public record OrderItemRequest(
        @Schema(description = "Descrição do item", example = "Camiseta",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Size(max = 255)
        String description,

        @Schema(description = "Quantidade, deve ser um inteiro positivo", example = "2",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @Positive
        Integer quantity,

        @Schema(description = "Preço unitário, mínimo de 0,01", example = "49.90",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @DecimalMin(value = "0.01")
        BigDecimal unitPrice) {
}
