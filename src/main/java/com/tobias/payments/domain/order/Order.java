package com.tobias.payments.domain.order;

import com.tobias.payments.domain.item.Item;
import com.tobias.payments.domain.user.User;
import com.tobias.payments.infra.exception.InvalidStatusTransitionException;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "orders")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "customer_name")
    private String customerName;

    @Column(name = "customer_email")
    private String customerEmail;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(name = "total_amount")
    private BigDecimal totalAmount;

    @Column(name = "status")
    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<Item> items = new LinkedHashSet<>();


    public Order(String customerName, String customerEmail) {
        this(customerName, customerEmail, null);
    }

    public Order(String customerName, String customerEmail, User owner) {
        this.customerName = customerName;
        this.customerEmail = customerEmail;
        this.owner = owner;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
        this.status = OrderStatus.CREATED;
    }

    public void addItem(Item item) {
        item.setOrder(this);
        items.add(item);
        recalculateTotal();
    }

    public void updateStatus(final OrderStatus newStatus) {
        if (this.status == newStatus) {
            return;
        }
        if (!this.status.canTransitionTo(newStatus)) {
            throw new InvalidStatusTransitionException(this.status, newStatus);
        }
        this.status = newStatus;
        this.updatedAt = Instant.now();
    }


    public void recalculateTotal() {
        this.totalAmount = items.stream()
                .map(Item::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.updatedAt = Instant.now();
    }
}
