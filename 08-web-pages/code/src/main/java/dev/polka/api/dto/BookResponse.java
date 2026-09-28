package dev.polka.api.dto;

import dev.polka.repository.BookAvailability;

/**
 * Книга в ответе API. Это DTO (Data Transfer Object) — объект только для передачи данных.
 * Мы сами решаем, какие поля видит клиент, и не отдаём наружу сущности.
 */
public record BookResponse(
        Long id,
        String title,
        String author,
        Integer publishedYear,
        int totalCopies,
        long available) {

    public static BookResponse from(BookAvailability book) {
        return new BookResponse(
                book.getId(),
                book.getTitle(),
                book.getAuthor(),
                book.getPublishedYear(),
                book.getTotalCopies(),
                book.getAvailable());
    }
}
