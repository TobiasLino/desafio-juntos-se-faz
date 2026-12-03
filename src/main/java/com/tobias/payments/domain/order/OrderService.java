package com.tobias.payments.domain.order;

import com.tobias.payments.domain.item.Item;
import com.tobias.payments.domain.user.User;
import com.tobias.payments.domain.user.UserRepository;
import com.tobias.payments.infra.exception.OrderNotFoundException;
import com.tobias.payments.infra.exception.UserNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository repository;
    private final UserRepository userRepository;

    @Transactional
    public Order create(String customerName, String customerEmail, List<Item> items, String ownerEmail) {
        User owner = userRepository.findByEmail(ownerEmail)
                .orElseThrow(() -> new UserNotFoundException("Usuário autenticado não encontrado"));
        Order order = new Order(customerName.trim(), customerEmail.trim().toLowerCase(), owner);
        items.forEach(order::addItem);
        if (order.getTotalAmount().signum() <= 0) {
            throw new IllegalArgumentException("O valor total do pedido deve ser positivo");
        }
        return repository.save(order);
    }

    @Transactional(readOnly = true)
    public Order findById(Long id, String ownerEmail, boolean operator) {
        return (operator ? repository.findById(id) : repository.findByIdAndOwner_Email(id, ownerEmail))
                .orElseThrow(() -> new OrderNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<Order> findAll(String ownerEmail, boolean operator) {
        return operator ? repository.findAll() : repository.findAllByOwner_Email(ownerEmail);
    }

    @Transactional
    public Order cancel(Long id, String ownerEmail, boolean operator) {
        Order order = findById(id, ownerEmail, operator);
        order.updateStatus(OrderStatus.CANCELED);
        return repository.save(order);
    }
}
