package com.tobias.payments.domain.payment.event;

import com.tobias.payments.domain.payment.Payment;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table
@AllArgsConstructor
@NoArgsConstructor
@Getter
public class PaymentEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @Column(name = "provider_event_id")
    private String providerEventId;

    @Column(name = "event_type")
    private String eventType;

    @Column(name = "previous_status")
    private String previousStatus;

    @Column(name = "new_status")
    private String newStatus;

    @Column(name = "source")
    private String source;

    @Column(name = "gateway_status")
    private String gatewayStatus;

    @Column(name = "created_at")
    private Instant createdAt;

    public PaymentEvent(Payment payment, String providerEventId, String eventType,
                        String previousStatus, String newStatus, String source, String gatewayStatus) {
        this.payment = payment;
        this.providerEventId = providerEventId;
        this.eventType = eventType;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.source = source;
        this.gatewayStatus = gatewayStatus;
        this.createdAt = Instant.now();
    }
}
