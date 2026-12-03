package com.tobias.payments.infra.integration.gateway;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "payment.gateway")
public record PaymentGatewayProperties(
        @NotBlank String baseUrl,
        @NotBlank String token,
        Duration connectTimeout,
        Duration readTimeout,
        String webhookSecret) {

    public PaymentGatewayProperties {
        if (connectTimeout == null) connectTimeout = Duration.ofSeconds(2);
        if (readTimeout == null) readTimeout = Duration.ofSeconds(5);
        if (webhookSecret == null) webhookSecret = "";
    }
}
