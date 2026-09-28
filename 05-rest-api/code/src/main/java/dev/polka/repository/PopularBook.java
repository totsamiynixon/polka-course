package dev.polka.repository;

/**
 * Строка отчёта «популярные книги». JdbcClient сам разложит колонки результата
 * по полям record'а: id → id, times_borrowed → timesBorrowed.
 */
public record PopularBook(Long id, String title, String author, long timesBorrowed) {
}
