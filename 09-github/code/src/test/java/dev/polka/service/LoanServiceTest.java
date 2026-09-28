package dev.polka.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import dev.polka.domain.Book;
import dev.polka.domain.Loan;
import dev.polka.domain.Role;
import dev.polka.domain.User;
import dev.polka.repository.BookRepository;
import dev.polka.repository.LoanRepository;
import dev.polka.repository.UserRepository;

/**
 * Unit-тесты правил выдачи. Никакого Spring и никакой базы: репозитории заменены
 * моками (объектами-«дублёрами»), поэтому тесты выполняются за миллисекунды.
 */
@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    // «Замороженное» время: в тестах всегда 1 октября 2026, 10:00
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 1, 10, 0);

    @Mock
    LoanRepository loans;
    @Mock
    BookRepository books;
    @Mock
    UserRepository users;

    LoanService service;

    final User anna = user(2L, "Анна", Role.USER);
    final User boris = user(3L, "Борис", Role.USER);
    final User admin = user(1L, "Администратор", Role.ADMIN);
    final Book cleanCode = book(1L, "Чистый код", 2);

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new LoanService(loans, books, users, fixedClock);
    }

    // ---------- borrow ----------

    @Test
    @DisplayName("Выдача: книга выдаётся ровно на 14 дней")
    void borrowCreatesLoanFor14Days() {
        // given — подготовка: что «вернут» репозитории
        when(users.findById(2L)).thenReturn(Optional.of(anna));
        when(books.findById(1L)).thenReturn(Optional.of(cleanCode));
        when(loans.save(any(Loan.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // when — действие, которое проверяем
        Loan loan = service.borrow(2L, 1L);

        // then — проверка результата
        assertThat(loan.getUser()).isEqualTo(anna);
        assertThat(loan.getBook()).isEqualTo(cleanCode);
        assertThat(loan.getBorrowedAt()).isEqualTo(NOW);
        assertThat(loan.getDueAt()).isEqualTo(LocalDateTime.of(2026, 10, 15, 10, 0));
    }

    // Граничные значения лимита: 0, 1, 2 книги на руках — можно взять ещё; 3 и больше — нельзя
    @ParameterizedTest(name = "на руках {0} → можно взять ещё одну")
    @ValueSource(longs = {0, 1, 2})
    void borrowAllowedBelowLimit(long booksOnHands) {
        when(users.findById(2L)).thenReturn(Optional.of(anna));
        when(books.findById(1L)).thenReturn(Optional.of(cleanCode));
        when(loans.countByUserIdAndReturnedAtIsNull(2L)).thenReturn(booksOnHands);
        when(loans.save(any(Loan.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThatCode(() -> service.borrow(2L, 1L)).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "на руках {0} → отказ")
    @ValueSource(longs = {3, 4})
    void borrowRefusedAtLimit(long booksOnHands) {
        when(users.findById(2L)).thenReturn(Optional.of(anna));
        when(books.findById(1L)).thenReturn(Optional.of(cleanCode));
        when(loans.countByUserIdAndReturnedAtIsNull(2L)).thenReturn(booksOnHands);

        assertThatThrownBy(() -> service.borrow(2L, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("3 книги");
        verify(loans, never()).save(any()); // главное: ничего не сохранили
    }

    @Test
    @DisplayName("Выдача: отказ, если все экземпляры на руках")
    void borrowRefusedWhenAllCopiesTaken() {
        when(users.findById(2L)).thenReturn(Optional.of(anna));
        when(books.findById(1L)).thenReturn(Optional.of(cleanCode)); // экземпляров: 2
        when(loans.countByBookIdAndReturnedAtIsNull(1L)).thenReturn(2L); // выдано: 2

        assertThatThrownBy(() -> service.borrow(2L, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Все экземпляры «Чистый код» сейчас на руках");
        verify(loans, never()).save(any());
    }

    @Test
    @DisplayName("Выдача: одну и ту же книгу дважды взять нельзя")
    void borrowRefusedWhenSameBookAlreadyOnHands() {
        when(users.findById(2L)).thenReturn(Optional.of(anna));
        when(books.findById(1L)).thenReturn(Optional.of(cleanCode));
        when(loans.existsByUserIdAndBookIdAndReturnedAtIsNull(2L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.borrow(2L, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Эта книга уже у вас на руках");
    }

    @Test
    @DisplayName("Выдача: несуществующая книга — NotFoundException")
    void borrowUnknownBook() {
        when(users.findById(2L)).thenReturn(Optional.of(anna));
        when(books.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.borrow(2L, 999L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("999");
    }

    // ---------- returnBook ----------

    @Test
    @DisplayName("Возврат: читатель возвращает свою книгу")
    void returnByOwner() {
        Loan loan = activeLoan(10L, anna, cleanCode);
        when(loans.findWithDetailsById(10L)).thenReturn(Optional.of(loan));
        when(users.findById(2L)).thenReturn(Optional.of(anna));

        service.returnBook(2L, 10L);

        assertThat(loan.getReturnedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("Возврат: чужую книгу вернуть нельзя")
    void returnByAnotherReaderIsForbidden() {
        Loan loan = activeLoan(10L, anna, cleanCode);
        when(loans.findWithDetailsById(10L)).thenReturn(Optional.of(loan));
        when(users.findById(3L)).thenReturn(Optional.of(boris));

        assertThatThrownBy(() -> service.returnBook(3L, 10L))
                .isInstanceOf(ForbiddenException.class);
        assertThat(loan.isActive()).isTrue(); // книга по-прежнему числится за Анной
    }

    @Test
    @DisplayName("Возврат: администратор может отметить возврат за читателя")
    void returnByAdmin() {
        Loan loan = activeLoan(10L, anna, cleanCode);
        when(loans.findWithDetailsById(10L)).thenReturn(Optional.of(loan));
        when(users.findById(1L)).thenReturn(Optional.of(admin));

        service.returnBook(1L, 10L);

        assertThat(loan.isActive()).isFalse();
    }

    @Test
    @DisplayName("Возврат: второй раз вернуть ту же выдачу нельзя")
    void returnTwiceIsRefused() {
        Loan loan = activeLoan(10L, anna, cleanCode);
        loan.markReturned(NOW.minusDays(1));
        when(loans.findWithDetailsById(10L)).thenReturn(Optional.of(loan));
        when(users.findById(2L)).thenReturn(Optional.of(anna));

        assertThatThrownBy(() -> service.returnBook(2L, 10L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Эта книга уже возвращена");
    }

    // ---------- вспомогательные методы: собираем тестовые объекты ----------

    static User user(Long id, String name, Role role) {
        User user = new User(name + "@polka.dev", name, "hash", role);
        // id обычно выдаёт база. В unit-тесте базы нет, поэтому ставим id напрямую в поле
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    static Book book(Long id, String title, int copies) {
        Book book = new Book(title, "Автор", 2020, copies);
        ReflectionTestUtils.setField(book, "id", id);
        return book;
    }

    static Loan activeLoan(Long id, User user, Book book) {
        Loan loan = new Loan(user, book, NOW.minusDays(5), NOW.plusDays(9));
        ReflectionTestUtils.setField(loan, "id", id);
        return loan;
    }
}
