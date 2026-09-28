package dev.polka.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Читатель. Сущность (entity) — это Java-класс, который Hibernate связывает с таблицей:
 * один объект = одна строка таблицы users.
 */
@Entity
@Table(name = "users") // без этого Hibernate искал бы таблицу "user" — а это зарезервированное слово
public class User {

    @Id                                                  // первичный ключ
    @GeneratedValue(strategy = GenerationType.IDENTITY)  // значение выдаёт БД (BIGSERIAL)
    private Long id;

    private String email;

    private String name;

    private String password;

    @Enumerated(EnumType.STRING) // хранить роль текстом 'ADMIN', а не номером 1
    private Role role;

    // Hibernate создаёт объект через пустой конструктор, а потом заполняет поля из строки БД.
    // protected — чтобы в обычном коде им не пользовались.
    protected User() {
    }

    public User(String email, String name, String password, Role role) {
        this.email = email;
        this.name = name;
        this.password = password;
        this.role = role;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getPassword() {
        return password;
    }

    public Role getRole() {
        return role;
    }
}
