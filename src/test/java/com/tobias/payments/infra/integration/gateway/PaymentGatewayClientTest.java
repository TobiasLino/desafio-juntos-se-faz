package com.tobias.payments.infra.integration.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PaymentGatewayClientTest {

    private MockRestServiceServer server;
    private PaymentGatewayClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://gateway.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new PaymentGatewayClient(builder.build());
    }

    @Test
    void cancelWithoutOptionalReasonSendsEmptyJsonBody() {
        server.expect(requestTo("https://gateway.test/payments/pay_1/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{}"))
                .andRespond(withSuccess(
                        "{\"id\":\"pay_1\",\"status\":\"cancelled\",\"simulated\":true}",
                        MediaType.APPLICATION_JSON));

        assertEquals("cancelled", client.cancelPayment("pay_1", null).status());
        server.verify();
    }
}
