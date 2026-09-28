package dev.polka.api;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.polka.api.dto.BookRequest;
import dev.polka.api.dto.BookResponse;
import dev.polka.api.dto.PageResponse;
import dev.polka.domain.Book;
import dev.polka.service.BookService;
import jakarta.validation.Valid;

/**
 * REST API каталога. Контроллер отвечает только за HTTP: разобрать запрос,
 * вызвать сервис, упаковать ответ. Никаких бизнес-правил здесь нет.
 */
@RestController
@RequestMapping("/api/books") // общий префикс для всех методов класса
public class BookApiController {

    private final BookService bookService;

    public BookApiController(BookService bookService) {
        this.bookService = bookService;
    }

    // GET /api/books?query=код&page=0&size=20
    @GetMapping
    public PageResponse<BookResponse> search(@RequestParam(defaultValue = "") String query,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(bookService.search(query, page, size).map(BookResponse::from));
    }

    // GET /api/books/5
    @GetMapping("/{id}")
    public BookResponse get(@PathVariable Long id) {
        return BookResponse.from(bookService.get(id));
    }

    // POST /api/books  + JSON в теле. Ответ: 201 Created и заголовок Location с адресом новой книги
    @PostMapping
    public ResponseEntity<BookResponse> create(@Valid @RequestBody BookRequest request) {
        Book book = bookService.create(
                request.title(), request.author(), request.publishedYear(), request.totalCopies());
        return ResponseEntity
                .created(URI.create("/api/books/" + book.getId()))
                .body(BookResponse.from(bookService.get(book.getId())));
    }

    // PUT /api/books/5  + JSON в теле: заменить данные книги целиком
    @PutMapping("/{id}")
    public BookResponse update(@PathVariable Long id, @Valid @RequestBody BookRequest request) {
        bookService.update(
                id, request.title(), request.author(), request.publishedYear(), request.totalCopies());
        return BookResponse.from(bookService.get(id));
    }

    // DELETE /api/books/5. Ответ: 204 No Content — всё получилось, а показывать нечего
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        bookService.delete(id);
    }
}
