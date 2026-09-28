package dev.polka.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import dev.polka.domain.User;

/**
 * Репозиторий — объект для работы с таблицей. Реализацию интерфейса Spring Data
 * напишет сам. Из JpaRepository мы бесплатно получаем findById, findAll, save,
 * delete, count и ещё десятки методов.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    // Метод по имени: Spring Data разберёт имя и сам построит запрос
    // SELECT ... FROM users WHERE email = ?
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
