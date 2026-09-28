-- Миграция 1: схема «Полки». Та же, что в уроке 02.
-- Flyway выполнит этот файл один раз и запомнит это в таблице flyway_schema_history.
-- ВАЖНО: уже применённую миграцию нельзя менять. Нужны изменения — создай V3__…, V4__… и т. д.

CREATE TABLE users (
    id        BIGSERIAL    PRIMARY KEY,
    email     VARCHAR(255) NOT NULL UNIQUE,
    name      VARCHAR(100) NOT NULL,
    password  VARCHAR(100) NOT NULL,
    role      VARCHAR(20)  NOT NULL DEFAULT 'USER'
              CHECK (role IN ('USER', 'ADMIN'))
);

CREATE TABLE books (
    id              BIGSERIAL    PRIMARY KEY,
    title           VARCHAR(255) NOT NULL,
    author          VARCHAR(255) NOT NULL,
    published_year  INT,
    total_copies    INT          NOT NULL CHECK (total_copies > 0)
);

CREATE TABLE loans (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT    NOT NULL REFERENCES users (id),
    book_id      BIGINT    NOT NULL REFERENCES books (id),
    borrowed_at  TIMESTAMP NOT NULL DEFAULT now(),
    due_at       TIMESTAMP NOT NULL,
    returned_at  TIMESTAMP,
    CHECK (due_at > borrowed_at)
);

CREATE INDEX idx_loans_user_id ON loans (user_id);
CREATE INDEX idx_loans_book_id ON loans (book_id);
