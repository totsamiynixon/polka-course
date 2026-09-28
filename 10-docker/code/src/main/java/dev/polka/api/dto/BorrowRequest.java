package dev.polka.api.dto;

import jakarta.validation.constraints.NotNull;

/** Тело запроса «взять книгу»: {"bookId": 5} */
public record BorrowRequest(

        @NotNull(message = "Укажите id книги")
        Long bookId) {
}
