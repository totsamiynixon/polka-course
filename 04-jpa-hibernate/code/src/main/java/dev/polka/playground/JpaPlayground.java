package dev.polka.playground;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.polka.domain.Loan;
import dev.polka.repository.BookRepository;
import dev.polka.repository.LoanRepository;
import dev.polka.repository.UserRepository;

/**
 * Песочница для урока 04, часть 2: то же самое, но через JPA и Hibernate.
 * CommandLineRunner — бин, метод run которого Spring вызовет один раз сразу после старта
 * приложения. Результаты смотри в консоли.
 * В уроке 05 обе песочницы удалим: данные будем смотреть через API.
 */
@Component
@Order(2)
public class JpaPlayground implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(JpaPlayground.class);

    private final BookRepository books;
    private final LoanRepository loans;
    private final UserRepository users;

    public JpaPlayground(BookRepository books, LoanRepository loans, UserRepository users) {
        this.books = books;
        this.loans = loans;
        this.users = users;
    }

    // Транзакция нужна для шага 5: без неё ленивые связи загрузить не получится.
    // Эксперимент: убери @Transactional и посмотри, что случится.
    @Override
    @Transactional(readOnly = true)
    public void run(String... args) {
        log.info("===== 1. Сколько книг в базе: {}", books.count());

        log.info("===== 2. Читатель по email (метод по имени)");
        users.findByEmail("anna@polka.dev")
                .ifPresent(user -> log.info("  {} — {}", user.getName(), user.getRole()));

        log.info("===== 3. Каталог: свободные экземпляры (нативный SQL из урока 02)");
        books.search("", PageRequest.of(0, 20))
                .forEach(book -> log.info("  {}: свободно {} из {}",
                        book.getTitle(), book.getAvailable(), book.getTotalCopies()));

        log.info("===== 4. Сколько книг на руках у Анны: {}",
                loans.countByUserIdAndReturnedAtIsNull(2L));

        log.info("===== 5. Проблема N+1: все выдачи через findAll()");
        List<Loan> all = loans.findAll();                       // 1 запрос за выдачами...
        for (Loan loan : all) {
            log.info("  {} → {}",
                    loan.getUser().getName(),                    // ...+ запрос за каждым читателем
                    loan.getBook().getTitle());                  // ...+ запрос за каждой книгой
        }

        log.info("===== 6. То же самое без N+1: join fetch");
        for (Loan loan : loans.findAllWithBookAndUser()) {       // ровно 1 запрос
            log.info("  {} → {}", loan.getUser().getName(), loan.getBook().getTitle());
        }
    }
}
