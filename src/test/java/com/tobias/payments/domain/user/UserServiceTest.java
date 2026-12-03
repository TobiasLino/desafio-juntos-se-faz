package com.tobias.payments.domain.user;

import com.tobias.payments.infra.exception.UserAlreadyRegisteredException;
import com.tobias.payments.infra.exception.UserNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository repository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @InjectMocks
    private UserService service;

    @Test
    void registersClientWithNormalizedEmailAndEncodedPassword() {
        when(repository.existsByEmail("ana@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password")).thenReturn("encoded-password");
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User user = service.register("Ana", " ANA@EXAMPLE.COM ", "password");

        assertEquals("ana@example.com", user.getEmail());
        assertEquals("encoded-password", user.getPassword());
        assertEquals(Role.CLIENT, user.getRole());
        verify(passwordEncoder).encode("password");
    }

    @Test
    void rejectsAlreadyRegisteredEmail() {
        when(repository.existsByEmail("ana@example.com")).thenReturn(true);

        assertThrows(UserAlreadyRegisteredException.class,
                () -> service.register("Ana", " ANA@EXAMPLE.COM ", "password"));

        verifyNoInteractions(passwordEncoder);
        verify(repository, never()).save(any());
    }

    @Test
    void findsUserByExactEmail() {
        User user = new User("Ana", "ana@example.com", "hash");
        when(repository.findByEmail("ana@example.com")).thenReturn(Optional.of(user));

        assertSame(user, service.findByEmail("ana@example.com"));
    }

    @Test
    void throwsWhenUserDoesNotExist() {
        when(repository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> service.findByEmail("missing@example.com"));
    }

    @Test
    void createsOperatorOnlyWhenEmailIsAbsent() {
        when(repository.existsByEmail("admin@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password")).thenReturn("encoded-password");
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.createOperatorIfAbsent("Operator", " ADMIN@EXAMPLE.COM ", "password");

        verify(repository).save(argThat(user -> user.getEmail().equals("admin@example.com")
                && user.getRole() == Role.OPERATOR && user.getPassword().equals("encoded-password")));
    }

    @Test
    void doesNotReplaceExistingOperator() {
        when(repository.existsByEmail("admin@example.com")).thenReturn(true);

        service.createOperatorIfAbsent("Operator", " ADMIN@EXAMPLE.COM ", "password");

        verify(repository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }
}
