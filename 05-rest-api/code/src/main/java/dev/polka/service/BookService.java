package dev.polka.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.polka.domain.Book;
import dev.polka.repository.BookAvailability;
import dev.polka.repository.BookRepository;
import dev.polka.repository.LoanRepository;

/**
 * Каталог книг: поиск, добавление, изменение, удаление.
 * Сервис ничего не знает про HTTP: его вызывают и REST API, и веб-страницы (урок 08).
 */
@Service
public class BookService {

    private static final Logger log = LoggerFactory.getLogger(BookService.class);

    private final BookRepository books;
    private final LoanRepository loans;

    public BookService(BookRepository books, LoanRepository loans) {
        this.books = books;
        this.loans = loans;
    }

    // readOnly = true: транзакция только для чтения — Hibernate не следит за изменениями,
    // это чуть быстрее и защищает от случайной записи
    @Transactional(readOnly = true)
    public Page<BookAvailability> search(String query, int page, int size) {
        // защита от странных параметров: страница не меньше 0, размер от 1 до 100
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100));
        return books.search(query == null ? "" : query.trim(), pageRequest);
    }

    @Transactional(readOnly = true)
    public BookAvailability get(Long id) {
        return books.findAvailabilityById(id)
                .orElseThrow(() -> new NotFoundException("Книга с id " + id + " не найдена"));
    }

    @Transactional
    public Book create(String title, String author, Integer publishedYear, int totalCopies) {
        Book book = books.save(new Book(title, author, publishedYear, totalCopies));
        log.info("Добавлена книга #{} «{}», экземпляров: {}", book.getId(), title, totalCopies);
        return book;
    }

    @Transactional
    public Book update(Long id, String title, String author, Integer publishedYear, int totalCopies) {
        Book book = findBook(id);
        long onLoan = loans.countByBookIdAndReturnedAtIsNull(id);
        if (totalCopies < onLoan) {
            throw new BusinessRuleException(
                    "Сейчас на руках " + onLoan + " экз. этой книги — нельзя оставить меньше");
        }
        book.update(title, author, publishedYear, totalCopies);
        // save() не нужен: книга загружена в этой транзакции, Hibernate сам заметит
        // изменения и выполнит UPDATE при коммите (это называется dirty checking)
        log.info("Изменена книга #{} «{}»", id, title);
        return book;
    }

    @Transactional
    public void delete(Long id) {
        Book book = findBook(id);
        if (loans.countByBookIdAndReturnedAtIsNull(id) > 0) {
            throw new BusinessRuleException(
                    "Книга «" + book.getTitle() + "» сейчас у читателя — удалить её нельзя");
        }
        // Сначала удаляем историю выдач: на книгу ссылается внешний ключ loans.book_id.
        // Оба удаления идут в одной транзакции: выполнятся либо оба, либо ни одного.
        loans.deleteAllByBookId(id);
        books.delete(book);
        log.info("Удалена книга #{} «{}» вместе с историей выдач", id, book.getTitle());
    }

    private Book findBook(Long id) {
        return books.findById(id)
                .orElseThrow(() -> new NotFoundException("Книга с id " + id + " не найдена"));
    }
}
