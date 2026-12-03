package com.tobias.payments.restapi.controller;

import com.tobias.payments.domain.item.Item;
import com.tobias.payments.domain.order.Order;
import com.tobias.payments.domain.order.OrderService;
import com.tobias.payments.domain.payment.PaymentService;
import com.tobias.payments.restapi.dto.order.CreateOrderRequest;
import com.tobias.payments.restapi.dto.order.OrderResponse;
import com.tobias.payments.restapi.dto.order.PaymentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Pedidos", description = "Criação e acompanhamento de pedidos e pagamentos")
@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    @Operation(summary = "Cria um pedido",
            description = "Calcula o total com base nos itens informados e vincula o pedido ao usuário autenticado.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pedido criado", content = @Content(schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "400", description = "Dados inválidos",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente ou inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest request,
                                                @Parameter(hidden = true) Authentication authentication) {
        List<Item> items = request.items().stream()
                .map(item -> new Item(item.description(), item.quantity(), item.unitPrice()))
                .toList();
        Order order = orderService.create(
                request.customerName(), request.customerEmail(), items, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(OrderResponse.from(order));
    }

    @Operation(summary = "Lista pedidos",
            description = "Clientes veem apenas seus pedidos; operadores podem consultar todos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pedidos encontrados",
                    content = @Content(array = @io.swagger.v3.oas.annotations.media.ArraySchema(
                            schema = @Schema(implementation = OrderResponse.class)))),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente ou inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping
    public List<OrderResponse> list(@Parameter(hidden = true) Authentication authentication) {
        return orderService.findAll(authentication.getName(), isOperator(authentication))
                .stream().map(OrderResponse::from).toList();
    }

    @Operation(summary = "Consulta um pedido por ID",
            description = "Clientes só podem consultar os próprios pedidos; operadores podem consultar qualquer pedido.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pedido encontrado",
                    content = @Content(schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "400", description = "ID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente ou inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Pedido inexistente ou pertencente a outro cliente",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "500", description = "Erro inesperado ao consultar o pedido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{id}")
    public OrderResponse get(@Parameter(description = "Identificador do pedido", example = "42")
                             @PathVariable Long id, @Parameter(hidden = true) Authentication authentication) {
        return OrderResponse.from(orderService.findById(
                id, authentication.getName(), isOperator(authentication)));
    }

    @Operation(summary = "Cancela um pedido",
            description = "Cancela o pedido conforme as transições permitidas. Repetir o cancelamento de um pedido já cancelado retorna o pedido sem erro. Requer autenticação com token JWT.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pedido cancelado",
                    content = @Content(schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "400", description = "ID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente ou inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Pedido inexistente ou pertencente a outro cliente",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Transição de estado não permitida",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "500", description = "Erro inesperado ao cancelar o pedido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@Parameter(description = "Identificador do pedido", example = "42")
                                @PathVariable Long id, @Parameter(hidden = true) Authentication authentication) {
        return OrderResponse.from(orderService.cancel(
                id, authentication.getName(), isOperator(authentication)));
    }

    @Operation(summary = "Cria pagamento Pix para o pedido",
            description = "Clientes só podem cobrar seus próprios pedidos. Envie Idempotency-Key para repetir a chamada sem duplicar a cobrança.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pagamento criado ou já existente para a chave informada",
                    content = @Content(schema = @Schema(implementation = PaymentResponse.class))),
            @ApiResponse(responseCode = "400", description = "ID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente ou inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Pedido inexistente ou pertencente a outro cliente",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Chave idempotente em conflito ou estado do pedido não permite criar pagamento",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "500", description = "Erro inesperado ao comunicar com o gateway",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{id}/payments")
    public ResponseEntity<PaymentResponse> createPayment(
            @Parameter(description = "Identificador do pedido", example = "42")
            @PathVariable Long id,
            @Parameter(hidden = true) Authentication authentication,
            @Parameter(description = "Chave única por tentativa lógica de cobrança; reutilizá-la no mesmo pedido evita criar outra cobrança",
                    example = "order-42-payment-1")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(PaymentResponse.from(paymentService.createForOrder(
                        id, idempotencyKey, authentication.getName(), isOperator(authentication))));
    }

    @Operation(summary = "Consulta o pagamento mais recente de um pedido",
            description = "Clientes só podem consultar pagamentos dos próprios pedidos; operadores podem consultar qualquer pedido.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pagamento encontrado",
                    content = @Content(schema = @Schema(implementation = PaymentResponse.class))),
            @ApiResponse(responseCode = "400", description = "ID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente ou inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Pedido inexistente, de outro cliente ou sem pagamento",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "500", description = "Erro inesperado ao consultar o pagamento",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{id}/payments/latest")
    public PaymentResponse getLatestPayment(@Parameter(description = "Identificador do pedido", example = "42")
                                            @PathVariable Long id, @Parameter(hidden = true) Authentication authentication) {
        return PaymentResponse.from(paymentService.findLatestByOrder(
                id, authentication.getName(), isOperator(authentication)));
    }

    private static boolean isOperator(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_OPERATOR"));
    }
}
