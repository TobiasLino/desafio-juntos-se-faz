package com.tobias.payments.restapi.dto.order;

import com.tobias.payments.domain.item.Item;
import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.order.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(description = "Pedido e seus itens")
public record OrderResponse(
        @Schema(description = "Identificador do pedido", example = "42")
        Long id,

        @Schema(description = "Nome do cliente", example = "Maria Silva")
        String customerName,

        @Schema(description = "E-mail do cliente", example = "maria@email.com")
        String customerEmail,

        @Schema(description = "Valor total calculado a partir dos itens", example = "99.80")
        BigDecimal totalAmount,

        @Schema(description = "Estado atual do pedido", example = "CREATED",
                allowableValues = {"CREATED", "PAID", "CANCELED"})
        OrderStatus status,

        @Schema(description = "Data e hora de criação em UTC", example = "2026-01-15T10:30:00Z",
                format = "date-time")
        Instant createdAt,

        @Schema(description = "Data e hora da última atualização em UTC", example = "2026-01-15T10:30:00Z",
                format = "date-time")
        Instant updatedAt,

        @Schema(description = "Itens associados ao pedido")
        List<OrderItemResponse> items) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getCustomerName(), order.getCustomerEmail(),
                order.getTotalAmount(), order.getStatus(), order.getCreatedAt(), order.getUpdatedAt(),
                order.getItems().stream().map(OrderItemResponse::from).toList());
    }

    @Schema(description = "Item persistido no pedido")
    public record OrderItemResponse(
            @Schema(description = "Identificador do item", example = "7")
            Long id,
            @Schema(description = "Descrição do item", example = "Camiseta")
            String description,
            @Schema(description = "Quantidade", example = "2")
            Integer quantity,
            @Schema(description = "Preço unitário", example = "49.90")
            BigDecimal unitPrice,
            @Schema(description = "Total do item (quantidade multiplicada pelo preço unitário)", example = "99.80")
            BigDecimal total) {
        public static OrderItemResponse from(Item item) {
            return new OrderItemResponse(item.getId(), item.getDescription(), item.getQuantity(),
                    item.getUnitPrice(), item.getTotal());
        }
    }
}
