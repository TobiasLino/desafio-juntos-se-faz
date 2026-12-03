package com.tobias.payments.infra.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.core.MethodParameter;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DefaultExceptionHandlerTest {

    private final TestableDefaultExceptionHandler handler = new TestableDefaultExceptionHandler();

    @Test
    void mapsBeanValidationErrorsToBadRequestWithFieldViolations() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "name", null));
        binding.addError(new FieldError("request", "email", "Formato inválido"));
        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(methodParameter("validRequest", String.class), binding);

        var response = handler.exposeMethodArgumentNotValid(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ProblemDetail problem = assertInstanceOf(ProblemDetail.class, response.getBody());
        assertEquals("Erro de validação", problem.getTitle());
        assertEquals("Um ou mais campos são inválidos", problem.getDetail());
        assertEquals(List.of(
                new FieldViolation("name", "Valor inválido"),
                new FieldViolation("email", "Formato inválido")), problem.getProperties().get("errors"));
    }

    @Test
    void mapsConstraintViolationsToBadRequest() {
        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        Path propertyPath = mock(Path.class);
        when(propertyPath.toString()).thenReturn("createOrder.id");
        when(violation.getPropertyPath()).thenReturn(propertyPath);
        when(violation.getMessage()).thenReturn("deve ser positivo");

        ProblemDetail problem = handler.handleConstraint(new ConstraintViolationException(Set.of(violation)));

        assertProblem(problem, HttpStatus.BAD_REQUEST, "Erro de validação", "Parâmetros inválidos");
        assertEquals(List.of(new FieldViolation("createOrder.id", "deve ser positivo")),
                problem.getProperties().get("errors"));
    }

    @Test
    void mapsUnreadableRequestBodyToBadRequest() {
        HttpMessageNotReadableException exception = new HttpMessageNotReadableException(
                "JSON inválido", new MockHttpInputMessage("{}".getBytes(StandardCharsets.UTF_8)));

        var response = handler.exposeUnreadableBody(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ProblemDetail problem = assertInstanceOf(ProblemDetail.class, response.getBody());
        assertEquals("Corpo da requisição inválido", problem.getDetail());
    }

    @Test
    void mapsAccessDeniedToForbidden() {
        assertProblem(handler.handleAccessDenied(new AccessDeniedException("negado")),
                HttpStatus.FORBIDDEN, null, "Você não tem permissão para acessar este recurso");
    }

    @Test
    void mapsDuplicateUserToConflict() {
        assertProblem(handler.handleUserAlreadyRegisteredException(
                        new UserAlreadyRegisteredException("e-mail já cadastrado")),
                HttpStatus.CONFLICT, null, "e-mail já cadastrado");
    }

    @Test
    void mapsPathTypeMismatchToBadRequest() throws Exception {
        MethodParameter parameter = methodParameter("pathParameter", Long.class);
        MethodArgumentTypeMismatchException exception = new MethodArgumentTypeMismatchException(
                "abc", Long.class, "id", parameter, new IllegalArgumentException("not a number"));

        ProblemDetail problem = handler.handleArgumentTypeMismatchException(exception);

        assertProblem(problem, HttpStatus.BAD_REQUEST, null, "Valor inválido para o parâmetro 'id'");
    }

    @Test
    void mapsMissingUserToNotFound() {
        assertProblem(handler.handleUserNotFoundException(new UserNotFoundException("usuário ausente")),
                HttpStatus.NOT_FOUND, null, "usuário ausente");
    }

    @Test
    void mapsUnknownUsernameToUnauthorized() {
        assertProblem(handler.handleUsernameNotFoundException(new UsernameNotFoundException("ausente")),
                HttpStatus.UNAUTHORIZED, null, "ausente");
    }

    @Test
    void mapsMalformedLoginCredentialsToUnauthorized() {
        assertProblem(handler.handleBadCredentials(new BadCredentialsException("credencial inválida")),
                HttpStatus.UNAUTHORIZED, null, "Email ou senha inválidos");
    }

    @Test
    void mapsOtherAuthenticationFailuresToUnauthorized() {
        assertProblem(handler.handleAuthentication(new AuthenticationServiceException("JWT inválido")),
                HttpStatus.UNAUTHORIZED, null, "Token ausente ou inválido");
    }

    @Test
    void mapsOptimisticLockFailureToConflict() {
        var exception = new ObjectOptimisticLockingFailureException("Pedido", 17L);

        assertProblem(handler.handleOptimisticLock(exception), HttpStatus.CONFLICT, null,
                "O pedido foi alterado por outra requisição, tente novamente");
    }

    @Test
    void mapsDataIntegrityFailureToConflict() {
        assertProblem(handler.handleDataIntegrityViolationException(
                        new DataIntegrityViolationException("duplicate key")),
                HttpStatus.CONFLICT, null, "A operação viola uma restrição de dados existente");
    }

    @Test
    void mapsUnexpectedExceptionToInternalServerError() {
        assertProblem(handler.handleException(new IOException("unexpected")),
                HttpStatus.INTERNAL_SERVER_ERROR, null, "Ocorreu um erro no sistema");
    }

    @Test
    void mapsInvalidStatusTransitionToConflict() {
        var exception = new InvalidStatusTransitionException(
                com.tobias.payments.domain.order.OrderStatus.CANCELED,
                com.tobias.payments.domain.order.OrderStatus.PAID);

        assertProblem(handler.handleInvalidStatusTransition(exception), HttpStatus.CONFLICT, null,
                exception.getMessage());
    }

    @Test
    void mapsGatewayFailuresToInternalServerError() {
        var rejected = new PaymentGatewayException.Rejected(422, "invalid_request");
        var transientFailure = new PaymentGatewayException.Transient(503, "unavailable");

        assertProblem(handler.handlePaymentGatewayException(rejected), HttpStatus.INTERNAL_SERVER_ERROR,
                null, rejected.getMessage());
        assertProblem(handler.handlePaymentGatewayException(transientFailure), HttpStatus.INTERNAL_SERVER_ERROR,
                null, transientFailure.getMessage());
    }

    @Test
    void mapsMissingOrderAndPaymentToNotFound() {
        assertProblem(handler.handleOrderNotFoundException(new OrderNotFoundException(17L)),
                HttpStatus.NOT_FOUND, null, "Pedido 17 não encontrado");
        assertProblem(handler.handlePaymentNotFoundException(new PaymentNotFoundException("pay-17")),
                HttpStatus.NOT_FOUND, null, "Pagamento pay-17 não encontrado");
    }

    private static void assertProblem(
            ProblemDetail problem, HttpStatus status, String title, String detail) {
        assertEquals(status.value(), problem.getStatus());
        if (title != null) {
            assertEquals(title, problem.getTitle());
        }
        assertEquals(detail, problem.getDetail());
    }

    private MethodParameter methodParameter(String methodName, Class<?> parameterType) throws Exception {
        Method method = getClass().getDeclaredMethod(methodName, parameterType);
        return new MethodParameter(method, 0);
    }

    @SuppressWarnings("unused")
    private void validRequest(String body) {
    }

    @SuppressWarnings("unused")
    private void pathParameter(Long id) {
    }

    private static class TestableDefaultExceptionHandler extends DefaultExceptionHandler {
        ResponseEntity<Object> exposeMethodArgumentNotValid(MethodArgumentNotValidException exception) {
            return super.handleMethodArgumentNotValid(exception, new HttpHeaders(),
                    HttpStatus.BAD_REQUEST, new ServletWebRequest(new MockHttpServletRequest()));
        }

        ResponseEntity<Object> exposeUnreadableBody(HttpMessageNotReadableException exception) {
            return super.handleHttpMessageNotReadable(exception, new HttpHeaders(),
                    HttpStatus.BAD_REQUEST, new ServletWebRequest(new MockHttpServletRequest()));
        }
    }
}
