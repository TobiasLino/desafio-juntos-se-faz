package com.tobias.payments.infra.config;

import com.tobias.payments.infra.exception.PaymentGatewayException;
import com.tobias.payments.infra.integration.gateway.PaymentGatewayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.http.HttpClient;

@Configuration
@EnableConfigurationProperties(PaymentGatewayProperties.class)
public class PaymentGatewayConfig {

    private static final Logger log = LoggerFactory.getLogger(PaymentGatewayConfig.class);

    @Bean
    RestClient paymentGatewayRestClient(PaymentGatewayProperties props,
                                        RestClient.Builder builder,
                                        ObjectMapper objectMapper) {
        var httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(props.connectTimeout())
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(props.readTimeout());

        return builder
                .baseUrl(props.baseUrl())
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.token())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    throw translate(response, objectMapper);
                })
                .build();
    }

    private PaymentGatewayException translate(ClientHttpResponse response, ObjectMapper mapper)
            throws IOException {
        int status = response.getStatusCode().value();
        String code = "unknown";
        try {
            JsonNode body = mapper.readTree(response.getBody());
            if (body != null && body.hasNonNull("error")) {
                code = body.get("error").asText();
            }
        } catch (Exception ignored) {
            // TODO: corpo vazio ou fora do formato esperado
        }
        log.warn("Erro do gateway de pagamentos: status={} error={}", status, code);

        boolean transientError = status == 429 || status >= 500;
        return transientError
                ? new PaymentGatewayException.Transient(status, code)
                : new PaymentGatewayException.Rejected(status, code);
    }
}
