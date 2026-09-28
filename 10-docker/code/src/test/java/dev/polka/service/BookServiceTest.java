package dev.polka.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.polka.domain.Book;
import dev.polka.repository.BookRepository;
import dev.polka.repository.LoanRepository;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    BookRepository books;
    @Mock
    LoanRepository loans;

    // Mockito сам создаст BookService и передаст моки в его конструктор
    @InjectMocks
    BookService service;

    @Test
    @DisplayName("Нельзя оставить экземпляров меньше, чем сейчас выдано")
    void updateCannotSetFewerCopiesThanOnLoan() {
        Book book = new Book("Чистый код", "Роберт Мартин", 2008, 2);
        when(books.findById(1L)).thenReturn(Optional.of(book));
        when(loans.countByBookIdAndReturnedAtIsNull(1L)).thenReturn(2L);

        assertThatThrownBy(() -> service.update(1L, "Чистый код", "Роберт Мартин", 2008, 1))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(book.getTotalCopies()).isEqualTo(2); // книга не изменилась
    }

    @Test
    @DisplayName("Книгу, которая на руках, удалить нельзя")
    void deleteRefusedWhileBookIsOnLoan() {
        when(books.findById(6L)).thenReturn(Optional.of(new Book("Рефакторинг", "Мартин Фаулер", 2018, 1)));
        when(loans.countByBookIdAndReturnedAtIsNull(6L)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(6L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Рефакторинг");
        verify(loans, never()).deleteAllByBookId(anyLong());
        verify(books, never()).delete(any());
    }

    @Test
    @DisplayName("Удаление: сначала история выдач, потом сама книга")
    void deleteRemovesHistoryFirstThenBook() {
        Book book = new Book("Совершенный код", "Стив Макконнелл", 2004, 1);
        when(books.findById(2L)).thenReturn(Optional.of(book));
        // countByBookIdAndReturnedAtIsNull не настроен — мок по умолчанию вернёт 0

        service.delete(2L);

        // InOrder проверяет не только сами вызовы, но и их порядок
        InOrder order = inOrder(loans, books);
        order.verify(loans).deleteAllByBookId(2L); // иначе упадёт внешний ключ loans.book_id
        order.verify(books).delete(book);
    }
}
