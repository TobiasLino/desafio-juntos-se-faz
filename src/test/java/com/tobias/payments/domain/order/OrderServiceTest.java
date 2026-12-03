package com.tobias.payments.domain.order;

import com.tobias.payments.domain.item.Item;
import com.tobias.payments.domain.user.User;
import com.tobias.payments.domain.user.UserRepository;
import com.tobias.payments.infra.exception.OrderNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository repository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderService service;

    @Test
    void createCalculatesTotalAndNormalizesEmail() {
        when(repository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        User owner = new User("Ana Silva", "ana@example.com", "hashed-password");
        when(userRepository.findByEmail("ana@example.com")).thenReturn(java.util.Optional.of(owner));
        List<Item> items = List.of(
                new Item("Guia", 2, new BigDecimal("15.00")),
                new Item("E-book", 1, new BigDecimal("2.50")));

        Order order = service.create(" Ana Silva ", " ANA@EXAMPLE.COM ", items, "ana@example.com");

        assertEquals("Ana Silva", order.getCustomerName());
        assertEquals("ana@example.com", order.getCustomerEmail());
        assertEquals(new BigDecimal("32.50"), order.getTotalAmount());
        assertEquals(OrderStatus.CREATED, order.getStatus());
        assertSame(owner, order.getOwner());
        assertEquals(2, order.getItems().size());
        assertTrue(order.getItems().stream().allMatch(item -> item.getOrder() == order));
        verify(repository).save(order);
    }

    @Test
    void createRejectsZeroTotal() {
        when(userRepository.findByEmail("ana@example.com"))
                .thenReturn(java.util.Optional.of(new User("Ana", "ana@example.com", "hash")));
        assertThrows(IllegalArgumentException.class,
                () -> service.create("Ana", "ana@example.com",
                        List.of(new Item("Brinde", 1, BigDecimal.ZERO)), "ana@example.com"));
        verifyNoInteractions(repository);
    }

    @Test
    void statusTransitionRejectsReopeningCanceledOrder() {
        Order order = new Order("Ana", "ana@example.com");
        order.updateStatus(OrderStatus.CANCELED);
        assertThrows(RuntimeException.class, () -> order.updateStatus(OrderStatus.CREATED));
    }

    @Test
    void findsOwnedOrderById() {
        Order order = new Order("Ana", "ana@example.com");
        when(repository.findByIdAndOwner_Email(42L, "ana@example.com")).thenReturn(Optional.of(order));

        assertSame(order, service.findById(42L, "ana@example.com", false));
    }

    @Test
    void hidesOrdersOwnedByAnotherUser() {
        when(repository.findByIdAndOwner_Email(42L, "other@example.com")).thenReturn(Optional.empty());

        assertThrows(OrderNotFoundException.class,
                () -> service.findById(42L, "other@example.com", false));
    }

    @Test
    void listsOnlyOwnedOrdersForClient() {
        List<Order> orders = List.of(new Order("Ana", "ana@example.com"));
        when(repository.findAllByOwner_Email("ana@example.com")).thenReturn(orders);

        assertSame(orders, service.findAll("ana@example.com", false));
    }

    @Test
    void cancelsAndSavesOrder() {
        Order order = new Order("Ana", "ana@example.com");
        when(repository.findByIdAndOwner_Email(42L, "ana@example.com")).thenReturn(Optional.of(order));
        when(repository.save(order)).thenReturn(order);

        assertSame(order, service.cancel(42L, "ana@example.com", false));

        assertEquals(OrderStatus.CANCELED, order.getStatus());
        verify(repository).save(order);
    }
}
