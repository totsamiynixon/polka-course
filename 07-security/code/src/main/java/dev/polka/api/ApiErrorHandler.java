package dev.polka.api;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import dev.polka.service.BusinessRuleException;
import dev.polka.service.ForbiddenException;
import dev.polka.service.NotFoundException;

/**
 * Превращает исключения в понятные HTTP-ответы для всех контроллеров из пакета
 * dev.polka.api — поэтому в самих контроллерах нет ни одного try/catch.
 *
 * <p>Ответ об ошибке — в стандартном формате ProblemDetail (RFC 9457):
 * {"title": "Conflict", "status": 409, "detail": "...", "instance": "/api/loans"}
 *
 * <p>Наследуемся от ResponseEntityExceptionHandler: он уже умеет отдавать в этом формате
 * стандартные ошибки Spring (кривой JSON, нет нужного заголовка, id=abc вместо числа).
 * Нам остаётся добавить свои исключения.
 */
@RestControllerAdvice(basePackages = "dev.polka.api")
public class ApiErrorHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    /**
     * Не прошла проверка @Valid. Базовый класс уже вернул бы 400 в формате ProblemDetail,
     * мы только дописываем в ответ, какие поля и почему: {"errors": {"title": "Укажите название"}}.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        ProblemDetail problem = e.getBody(); // готовый ProblemDetail, который собрал Spring
        problem.setDetail("Некоторые поля заполнены неверно");
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : e.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        problem.setProperty("errors", errors);
        return handleExceptionInternal(e, problem, headers, status, request);
    }
}
