package dev.polka.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import dev.polka.domain.Loan;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    // Методы по имени. Spring Data понимает, что userId — это поле id внутри поля user.
    // SELECT count(*) FROM loans WHERE user_id = ? AND returned_at IS NULL
    long countByUserIdAndReturnedAtIsNull(Long userId);

    long countByBookIdAndReturnedAtIsNull(Long bookId);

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

    /** Только для эксперимента с N+1 в JpaPlayground. В уроке 05 удалим. */
    @Query("select l from Loan l join fetch l.book join fetch l.user order by l.id")
    List<Loan> findAllWithBookAndUser();
}
