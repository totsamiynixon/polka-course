-- =====================================================================
-- Схема «Полки»: три таблицы — читатели, книги и выдачи.
-- Запуск:  docker exec -i polka-db psql -U polka -d polka < sql/01-schema.sql
-- =====================================================================

-- Удаляем старые таблицы, чтобы скрипт можно было запускать повторно.
-- Порядок важен: сначала loans, потому что она ссылается на users и books.
DROP TABLE IF EXISTS loans;
DROP TABLE IF EXISTS books;
DROP TABLE IF EXISTS users;

-- Читатели. Таблица называется users, потому что user — зарезервированное слово в PostgreSQL.
CREATE TABLE users (
    id        BIGSERIAL    PRIMARY KEY,          -- уникальный номер строки, БД выдаёт сама: 1, 2, 3…
    email     VARCHAR(255) NOT NULL UNIQUE,      -- двух читателей с одним email быть не может
    name      VARCHAR(100) NOT NULL,
    password  VARCHAR(100) NOT NULL,             -- в уроке 07 здесь будет хэш пароля, а не сам пароль
    role      VARCHAR(20)  NOT NULL DEFAULT 'USER'
              CHECK (role IN ('USER', 'ADMIN'))  -- любое другое значение БД не примет
);

-- Книги. Одна строка — одно издание, у которого может быть несколько экземпляров.
CREATE TABLE books (
    id              BIGSERIAL    PRIMARY KEY,
    title           VARCHAR(255) NOT NULL,
    author          VARCHAR(255) NOT NULL,
    published_year  INT,                                  -- может быть NULL: год неизвестен
    total_copies    INT          NOT NULL CHECK (total_copies > 0)
);

-- Выдачи: кто, какую книгу, когда взял и когда вернул.
-- Это таблица-связка между users и books (связь «многие ко многим» с дополнительными полями).
CREATE TABLE loans (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT    NOT NULL REFERENCES users (id),   -- внешний ключ: только существующий читатель
    book_id      BIGINT    NOT NULL REFERENCES books (id),   -- внешний ключ: только существующая книга
    borrowed_at  TIMESTAMP NOT NULL DEFAULT now(),
    due_at       TIMESTAMP NOT NULL,                         -- вернуть до
    returned_at  TIMESTAMP,                                  -- NULL — книга ещё на руках
    CHECK (due_at > borrowed_at)
);

-- PostgreSQL не создаёт индексы на внешние ключи сам. А искать выдачи по читателю
-- и по книге мы будем постоянно — поэтому создаём их явно.
CREATE INDEX idx_loans_user_id ON loans (user_id);
CREATE INDEX idx_loans_book_id ON loans (book_id);
