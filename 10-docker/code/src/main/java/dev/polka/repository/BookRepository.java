package dev.polka.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import dev.polka.domain.Book;

public interface BookRepository extends JpaRepository<Book, Long> {

    /**
     * Каталог с поиском: книги + сколько экземпляров свободно.
     * Это тот самый запрос из урока 02, только с поиском и постраничным выводом.
     * nativeQuery = true: запрос уходит в PostgreSQL как есть, на обычном SQL.
     * countQuery нужен, чтобы посчитать общее число книг для Page.
     */
    @Query(value = """
            SELECT b.id             AS id,
                   b.title          AS title,
                   b.author         AS author,
                   b.published_year AS publishedYear,
                   b.total_copies   AS totalCopies,
                   b.total_copies - COUNT(l.id) AS available
            FROM books b
            LEFT JOIN loans l ON l.book_id = b.id AND l.returned_at IS NULL
            WHERE b.title ILIKE '%' || :query || '%'
               OR b.author ILIKE '%' || :query || '%'
            GROUP BY b.id
            ORDER BY b.title
            """,
            countQuery = """
            SELECT COUNT(*)
            FROM books b
            WHERE b.title ILIKE '%' || :query || '%'
               OR b.author ILIKE '%' || :query || '%'
            """,
            nativeQuery = true)
    Page<BookAvailability> search(@Param("query") String query, Pageable pageable);

    /** Одна книга + сколько экземпляров свободно. */
    @Query(value = """
            SELECT b.id             AS id,
                   b.title          AS title,
                   b.author         AS author,
                   b.published_year AS publishedYear,
                   b.total_copies   AS totalCopies,
                   b.total_copies - COUNT(l.id) AS available
            FROM books b
            LEFT JOIN loans l ON l.book_id = b.id AND l.returned_at IS NULL
            WHERE b.id = :id
            GROUP BY b.id
            """,
            nativeQuery = true)
    Optional<BookAvailability> findAvailabilityById(@Param("id") Long id);
}
