package dev.polka.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import dev.polka.domain.Loan;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    // Методы по имени. Spring Data понимает, что userId — это поле id внутри поля user.
    // SELECT count(*) FROM loans WHERE user_id = ? AND returned_at IS NULL
    long countByUserIdAndReturnedAtIsNull(Long userId);

    long countByBookIdAndReturnedAtIsNull(Long bookId);

    boolean existsByUserIdAndBookIdAndReturnedAtIsNull(Long userId, Long bookId);

    /**
     * JPQL — язык запросов JPA. Похож на SQL, но оперирует сущностями и их полями
     * (Loan, l.book, l.returnedAt), а не таблицами и колонками.
     * join fetch — загрузить книгу и читателя тем же запросом (лечит проблему N+1).
     */
    @Query("""
            select l from Loan l
            join fetch l.book
            join fetch l.user
            where l.user.id = :userId and l.returnedAt is null
            order by l.dueAt
            """)
    List<Loan> findActiveByUser(@Param("userId") Long userId);

    @Query("""
            select l from Loan l
            join fetch l.book
            join fetch l.user
            where l.id = :id
            """)
    Optional<Loan> findWithDetailsById(@Param("id") Long id);

    @Query("""
            select l from Loan l
            join fetch l.book
            join fetch l.user
            where l.returnedAt is null and l.dueAt < :now
            order by l.dueAt
            """)
    List<Loan> findOverdue(@Param("now") LocalDateTime now);

    /**
     * Удалить всю историю выдач книги одним запросом.
     * @Modifying — это изменяющий запрос (DELETE/UPDATE), а не SELECT.
     */
    @Modifying
    @Query("delete from Loan l where l.book.id = :bookId")
    void deleteAllByBookId(@Param("bookId") Long bookId);
}
