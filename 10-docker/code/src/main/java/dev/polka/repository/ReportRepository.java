package dev.polka.repository;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Отчёты на обычном SQL через JdbcClient — без JPA и Hibernate.
 *
 * <p>Не всё обязано идти через ORM. Для отчётов и аналитики удобнее написать
 * SQL самой: сущности тут не нужны, нужны только цифры. JdbcClient — тонкая обёртка
 * Spring над JDBC: он сам берёт соединение из пула, подставляет параметры,
 * закрывает ресурсы и превращает строки результата в объекты.
 */
@Repository
public class ReportRepository {

    private final JdbcClient jdbc;

    public ReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Самые популярные книги за всё время — запрос №12 из урока 02. */
    public List<PopularBook> findPopularBooks(int limit) {
        return jdbc.sql("""
                        SELECT b.id, b.title, b.author, COUNT(l.id) AS times_borrowed
                        FROM books b
                        JOIN loans l ON l.book_id = b.id
                        GROUP BY b.id
                        ORDER BY times_borrowed DESC, b.title
                        LIMIT :limit
                        """)
                .param("limit", limit)   // именованный параметр — та же защита, что у PreparedStatement
                .query(PopularBook.class)
                .list();
    }
}
