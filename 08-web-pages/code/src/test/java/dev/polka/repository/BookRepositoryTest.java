package dev.polka.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import dev.polka.TestcontainersConfiguration;
import dev.polka.domain.Book;
import dev.polka.domain.Loan;
import dev.polka.domain.Role;
import dev.polka.domain.User;

/**
 * Тест репозитория на НАСТОЯЩЕМ PostgreSQL. @DataJpaTest поднимает только JPA:
 * сущности, репозитории, Flyway. Каждый тест выполняется в транзакции,
 * которая в конце откатывается, — тесты не мешают друг другу.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // не подменять БД на встроенную
@Import(TestcontainersConfiguration.class)
class BookRepositoryTest {

    @Autowired
    BookRepository books;
    @Autowired
    LoanRepository loans;
    @Autowired
    UserRepository users;

    User reader;
    Book book;

    @BeforeEach
    void setUp() {
        // В тестовой базе уже есть данные из миграции V2, поэтому создаём свои
        // с уникальными названиями — так чужие строки не влияют на результат
        reader = users.save(new User("reader@test.dev", "Тестовый читатель", "hash", Role.USER));
        book = books.save(new Book("Тестирование на котиках", "Иван Тестов", 2024, 3));
    }

    @Test
    void searchCountsOnlyActiveLoans() {
        LocalDateTime now = LocalDateTime.now();
        loans.save(new Loan(reader, book, now.minusDays(1), now.plusDays(13)));       // на руках
        Loan returned = new Loan(reader, book, now.minusDays(30), now.minusDays(16));
        returned.markReturned(now.minusDays(20));                                     // уже вернули
        loans.save(returned);

        Page<BookAvailability> page = books.search("котиках", PageRequest.of(0, 10));

        assertThat(page.getContent()).singleElement().satisfies(found -> {
            assertThat(found.getTitle()).isEqualTo("Тестирование на котиках");
            assertThat(found.getTotalCopies()).isEqualTo(3);
            assertThat(found.getAvailable()).isEqualTo(2); // 3 экземпляра − 1 на руках
        });
    }

    @Test
    void searchIgnoresCaseAndLooksAtAuthor() {
        Page<BookAvailability> page = books.search("ТЕСТОВ", PageRequest.of(0, 10));

        assertThat(page.getContent())
                .extracting(BookAvailability::getTitle)
                .containsExactly("Тестирование на котиках");
    }

    @Test
    void findOverdueReturnsOnlyActiveLoansPastDueDate() {
        LocalDateTime now = LocalDateTime.now();
        Loan overdue = loans.save(new Loan(reader, book, now.minusDays(20), now.minusDays(6)));
        loans.save(new Loan(reader, book, now.minusDays(1), now.plusDays(13)));       // ещё не пора

        assertThat(loans.findOverdue(now))
                .filteredOn(loan -> loan.getUser().equals(reader))  // только наши, без данных из V2
                .extracting(Loan::getId)
                .containsExactly(overdue.getId());
    }
}
