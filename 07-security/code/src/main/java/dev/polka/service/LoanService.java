package dev.polka.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.polka.domain.Book;
import dev.polka.domain.Loan;
import dev.polka.domain.User;
import dev.polka.repository.BookRepository;
import dev.polka.repository.LoanRepository;
import dev.polka.repository.UserRepository;

/**
 * Выдача и возврат книг. Здесь живут все правила библиотеки.
 */
@Service
public class LoanService {

    // Логгер — «журнал» приложения. Сообщения попадают в консоль (а на сервере — в файлы
    // или систему сбора логов), по ним потом разбираются, что происходило.
    private static final Logger log = LoggerFactory.getLogger(LoanService.class);

    public static final int MAX_ACTIVE_LOANS = 3;
    public static final Duration LOAN_PERIOD = Duration.ofDays(14);

    private final LoanRepository loans;
    private final BookRepository books;
    private final UserRepository users;
    private final Clock clock;

    public LoanService(LoanRepository loans, BookRepository books, UserRepository users, Clock clock) {
        this.loans = loans;
        this.books = books;
        this.users = users;
        this.clock = clock;
    }

    /**
     * Взять книгу. @Transactional: все проверки и запись идут в одной транзакции.
     * Если где-то вылетит исключение, ничего не сохранится.
     */
    @Transactional
    public Loan borrow(Long userId, Long bookId) {
        User user = findUser(userId);
        Book book = books.findById(bookId)
                .orElseThrow(() -> new NotFoundException("Книга с id " + bookId + " не найдена"));

        if (loans.existsByUserIdAndBookIdAndReturnedAtIsNull(userId, bookId)) {
            throw new BusinessRuleException("Эта книга уже у вас на руках");
        }
        if (loans.countByUserIdAndReturnedAtIsNull(userId) >= MAX_ACTIVE_LOANS) {
            throw new BusinessRuleException(
                    "На руках уже " + MAX_ACTIVE_LOANS + " книги — сначала верните одну");
        }
        if (loans.countByBookIdAndReturnedAtIsNull(bookId) >= book.getTotalCopies()) {
            throw new BusinessRuleException("Все экземпляры «" + book.getTitle() + "» сейчас на руках");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        Loan loan = loans.save(new Loan(user, book, now, now.plus(LOAN_PERIOD)));
        // {} — место для параметра. Не склеиваем строку сами: если уровень INFO выключен,
        // логгер даже не будет собирать текст сообщения
        log.info("Выдача #{}: пользователь {} взял книгу {}, вернуть до {}",
                loan.getId(), userId, bookId, loan.getDueAt());
        return loan;
    }

    @Transactional
    public Loan returnBook(Long userId, Long loanId) {
        Loan loan = findLoanFor(userId, loanId);
        if (!loan.isActive()) {
            throw new BusinessRuleException("Эта книга уже возвращена");
        }
        loan.markReturned(LocalDateTime.now(clock)); // UPDATE выполнится сам при коммите
        log.info("Выдача #{}: книга {} возвращена (отметил пользователь {})",
                loanId, loan.getBook().getId(), userId);
        return loan;
    }

    @Transactional(readOnly = true)
    public Loan get(Long userId, Long loanId) {
        return findLoanFor(userId, loanId);
    }

    @Transactional(readOnly = true)
    public List<Loan> activeLoansOf(Long userId) {
        return loans.findActiveByUser(userId);
    }

    @Transactional(readOnly = true)
    public List<Loan> overdue() {
        return loans.findOverdue(LocalDateTime.now(clock));
    }

    /** Смотреть и возвращать выдачу может только тот, кто взял книгу, или администратор. */
    private Loan findLoanFor(Long userId, Long loanId) {
        Loan loan = loans.findWithDetailsById(loanId)
                .orElseThrow(() -> new NotFoundException("Выдача с id " + loanId + " не найдена"));
        User user = findUser(userId);
        boolean isOwner = loan.getUser().getId().equals(userId);
        if (!isOwner && !user.isAdmin()) {
            throw new ForbiddenException("Это чужая выдача");
        }
        return loan;
    }

    private User findUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id " + userId + " не найден"));
    }
}
