package dev.polka.api.dto;

import java.time.LocalDateTime;

import dev.polka.domain.Loan;

/** Выдача в ответе API. */
public record LoanResponse(
        Long id,
        Long bookId,
        String bookTitle,
        Long userId,
        String userName,
        LocalDateTime borrowedAt,
        LocalDateTime dueAt,
        LocalDateTime returnedAt,
        boolean overdue) {

    // Книга и читатель должны быть уже загружены (join fetch в репозитории),
    // иначе обращение к ним вне транзакции закончится LazyInitializationException.
    public static LoanResponse from(Loan loan, LocalDateTime now) {
        return new LoanResponse(
                loan.getId(),
                loan.getBook().getId(),
                loan.getBook().getTitle(),
                loan.getUser().getId(),
                loan.getUser().getName(),
                loan.getBorrowedAt(),
                loan.getDueAt(),
                loan.getReturnedAt(),
                loan.isOverdue(now));
    }
}
