package dev.polka.service;

/**
 * Нарушено бизнес-правило: лимит книг, нет свободных экземпляров и т. п.
 * Запрос корректный, но выполнить его сейчас нельзя. В API — ответ 409 Conflict.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
