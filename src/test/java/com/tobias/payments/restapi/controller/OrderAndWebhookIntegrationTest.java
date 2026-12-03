package com.tobias.payments.restapi.controller;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.tobias.payments.config.TestPersistenceConfiguration;
import com.tobias.payments.domain.user.User;
import com.tobias.payments.domain.user.UserRepository;
import com.tobias.payments.domain.user.Role;
import com.tobias.payments.domain.order.OrderRepository;
import com.tobias.payments.domain.order.OrderStatus;
import com.tobias.payments.domain.payment.PaymentRepository;
import com.tobias.payments.domain.payment.PaymentStatus;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestPersistenceConfiguration.class)
class OrderAndWebhookIntegrationTest {

    private static final String CLIENT_EMAIL = "client@example.com";
    private static final String OTHER_CLIENT_EMAIL = "other-client@example.com";
    private static final String OPERATOR_EMAIL = "operator@example.com";
    private static final WireMockServer GATEWAY = new WireMockServer(options().dynamicPort());

    static {
        GATEWAY.start();
    }

    @DynamicPropertySource
    static void gatewayProperties(DynamicPropertyRegistry registry) {
        registry.add("payment.gateway.base-url", GATEWAY::baseUrl);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @BeforeEach
    void resetGateway() {
        GATEWAY.resetAll();
        userRepository.findByEmail(CLIENT_EMAIL)
                .orElseGet(() -> userRepository.save(new User("Test Client", CLIENT_EMAIL, "not-used")));
        userRepository.findByEmail(OTHER_CLIENT_EMAIL)
                .orElseGet(() -> userRepository.save(new User("Other Client", OTHER_CLIENT_EMAIL, "not-used")));
        userRepository.findByEmail(OPERATOR_EMAIL)
                .orElseGet(() -> userRepository.save(new User(
                        "Test Operator", OPERATOR_EMAIL, "not-used", Role.OPERATOR)));
    }

    @Test
    void liquibaseSeedsDemoClientsOrdersAndPaymentStates() {
        assertEquals(Role.CLIENT,
                userRepository.findByEmail("ana.souza.demo@example.com").orElseThrow().getRole());
        assertEquals(Role.CLIENT,
                userRepository.findByEmail("bruno.costa.demo@example.com").orElseThrow().getRole());
        assertEquals(Role.CLIENT,
                userRepository.findByEmail("carla.mendes.demo@example.com").orElseThrow().getRole());

        var anaOrders = orderRepository.findAllByOwner_Email("ana.souza.demo@example.com");
        assertEquals(2, anaOrders.size());
        assertEquals(OrderStatus.CREATED,
                orderRepository.findById(910001L).orElseThrow().getStatus());
        assertEquals(2, orderRepository.findById(910001L).orElseThrow().getItems().size());
        assertEquals(OrderStatus.PAID,
                orderRepository.findById(910002L).orElseThrow().getStatus());
        assertEquals(OrderStatus.CANCELED,
                orderRepository.findById(910004L).orElseThrow().getStatus());
        assertEquals(PaymentStatus.APPROVED, paymentRepository
                .findFirstByOrderIdOrderByCreatedAtDesc(910002L).orElseThrow().getStatus());
        assertEquals(PaymentStatus.CANCELED, paymentRepository
                .findFirstByOrderIdOrderByCreatedAtDesc(910004L).orElseThrow().getStatus());
    }

    @AfterAll
    static void stopGateway() {
        GATEWAY.stop();
    }

    @Test
    void createsOrderChargesItAndProcessesWebhookIdempotently() throws Exception {
        MvcResult createdOrder = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/orders").with(user(CLIENT_EMAIL).roles("CLIENT"))
                        .contentType("application/json")
                        .content("""
                                {"customerName":"Ana Silva","customerEmail":"ana@example.com","items":[
                                  {"description":"Curso","quantity":2,"unitPrice":17.50}
                                ]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(35.0))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();
        long orderId = longField(createdOrder.getResponse().getContentAsString(), "id");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/orders").with(user(CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + orderId + ")]").isNotEmpty());

        GATEWAY.stubFor(post(urlEqualTo("/payments"))
                .withHeader("Authorization", equalTo("Bearer test-token"))
                .withHeader("Idempotency-Key", equalTo("order-" + orderId))
                .willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"id":"gw-payment-%d","status":"pending","amount":35.00,
                                 "currency":"BRL","method":"pix","reference":"%d",
                                 "environment":"sandbox","simulated":true,"pix_code":"000201-PAYMENT-CODE"}
                                """.formatted(orderId, orderId))));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/orders/{id}/payments", orderId).with(user(CLIENT_EMAIL).roles("CLIENT"))
                        .header("Idempotency-Key", "order-" + orderId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.gatewayPaymentId").value("gw-payment-" + orderId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.pixCode").value("000201-PAYMENT-CODE"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/orders/{id}/payments/latest", orderId).with(user(CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gatewayPaymentId").value("gw-payment-" + orderId));

        String event = """
                {"event_id":"event-%d","payment_id":"gw-payment-%d",
                 "status":"paid","type":"payment.approved","reference":"%d"}
                """.formatted(orderId, orderId, orderId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/webhooks/payments/juntos-se-faz")
                        .header("X-Webhook-Secret", "test-webhook-secret")
                        .contentType("application/json").content(event))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(false));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/orders/{id}", orderId).with(user(CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/webhooks/payments/juntos-se-faz")
                        .header("X-Webhook-Secret", "test-webhook-secret")
                        .contentType("application/json").content(event))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));

        GATEWAY.verify(1, postRequestedFor(urlEqualTo("/payments")));
    }

    @Test
    void validatesOrderInputAndRequiresAuthenticationForProtectedRoutes() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/orders"))
                .andExpect(status().isUnauthorized());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/orders").with(user(CLIENT_EMAIL).roles("CLIENT"))
                        .contentType("application/json")
                        .content("""
                                {"customerName":"","customerEmail":"not-an-email","items":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validação"))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    void exposesOpenApiDocumentWithControllerPathsAndRequestSchemas() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/orders'].get").exists())
                .andExpect(jsonPath("$.paths['/orders/{id}/payments'].post.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/webhooks/payments/juntos-se-faz'].post").exists())
                .andExpect(jsonPath("$.components.schemas.CreateOrderRequest").exists())
                .andExpect(jsonPath("$.components.schemas.PaymentWebhookRequest").exists());
    }

    @Test
    void registersAndAuthenticatesUser() throws Exception {
        String email = "test-" + UUID.randomUUID() + "@example.com";
        String request = """
                {"name":"Test User","email":"%s","password":"password123"}
                """.formatted(email);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/auth/register")
                        .contentType("application/json").content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"%s","password":"password123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"%s","password":"wrong-password"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsCancelingAnAlreadyCanceledOrderIdempotently() throws Exception {
        MvcResult createdOrder = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/orders")
                        .with(user(CLIENT_EMAIL).roles("CLIENT"))
                        .contentType("application/json")
                        .content("""
                                {"customerName":"Ana","customerEmail":"ana@example.com","items":[
                                  {"description":"Item","quantity":1,"unitPrice":10.00}
                                ]}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long orderId = longField(createdOrder.getResponse().getContentAsString(), "id");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/orders/{id}/cancel", orderId).with(user(CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/orders/{id}/cancel", orderId).with(user(CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"));
    }

    @Test
    void hidesAnotherClientsOrderAndPaymentFromClient() throws Exception {
        MvcResult createdOrder = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/orders")
                        .with(user(CLIENT_EMAIL).roles("CLIENT"))
                        .contentType("application/json")
                        .content("""
                                {"customerName":"Ana","customerEmail":"ana@example.com","items":[
                                  {"description":"Item","quantity":1,"unitPrice":10.00}
                                ]}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long orderId = longField(createdOrder.getResponse().getContentAsString(), "id");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/orders/{id}", orderId).with(user(OTHER_CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isNotFound());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/orders")
                        .with(user(OTHER_CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + orderId + ")]").doesNotExist());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/orders/{id}/payments", orderId).with(user(OTHER_CLIENT_EMAIL).roles("CLIENT")))
                .andExpect(status().isNotFound());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/orders")
                        .with(user(OPERATOR_EMAIL).roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + orderId + ")]").isNotEmpty());
    }

    @Test
    void webhookRequiresSharedSecretButNotJwt() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/webhooks/payments/juntos-se-faz")
                        .header("X-Webhook-Secret", "wrong-secret")
                        .contentType("application/json")
                        .content("""
                                {"event_id":"unauthenticated-event","payment_id":"unknown",
                                 "status":"paid"}
                                """))
                .andExpect(status().isForbidden());
    }

    private static long longField(String json, String field) {
        Matcher matcher = Pattern.compile("\\\"" + field + "\\\"\\s*:\\s*(\\d+)").matcher(json);
        if (!matcher.find()) throw new AssertionError("Campo numérico " + field + " ausente: " + json);
        return Long.parseLong(matcher.group(1));
    }
}
