-- =====================================================================
-- Транзакции и ограничения. Выполняй блоками, по одному, и читай ответы БД.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. Выдача книги в транзакции: Глеб берёт «Преступление и наказание»
-- ---------------------------------------------------------------------
BEGIN;

-- проверяем, что свободный экземпляр есть (ожидаем available = 1)
SELECT b.total_copies - COUNT(l.id) AS available
FROM books b
LEFT JOIN loans l ON l.book_id = b.id AND l.returned_at IS NULL
WHERE b.id = 9
GROUP BY b.id;

-- выдаём: borrowed_at заполнится сам (DEFAULT now())
INSERT INTO loans (user_id, book_id, due_at)
VALUES (5, 9, now() + interval '14 days');

COMMIT;

-- ---------------------------------------------------------------------
-- 2. ROLLBACK: передумали
-- ---------------------------------------------------------------------
BEGIN;

INSERT INTO loans (user_id, book_id, due_at)
VALUES (5, 10, now() + interval '14 days');

-- внутри транзакции новая выдача видна
SELECT COUNT(*) AS gleb_loans FROM loans WHERE user_id = 5;

ROLLBACK;

-- после отката её нет: у Глеба снова одна выдача
SELECT COUNT(*) AS gleb_loans FROM loans WHERE user_id = 5;

-- ---------------------------------------------------------------------
-- 3. База защищает себя: каждая команда ниже закончится ошибкой
-- ---------------------------------------------------------------------

-- CHECK: экземпляров должно быть больше нуля
INSERT INTO books (title, author, total_copies) VALUES ('Пустая книга', 'Никто', 0);

-- FOREIGN KEY: читателя с id = 999 не существует
INSERT INTO loans (user_id, book_id, due_at) VALUES (999, 1, now() + interval '14 days');

-- UNIQUE: такой email уже занят
INSERT INTO users (email, name, password) VALUES ('anna@polka.dev', 'Другая Анна', 'x');

-- FOREIGN KEY: на книгу ссылаются выдачи, удалить её нельзя
DELETE FROM books WHERE id = 1;

-- ---------------------------------------------------------------------
-- 4. Атомарность: «всё или ничего»
-- ---------------------------------------------------------------------
BEGIN;

-- Анна возвращает «Чистый код»…
UPDATE loans SET returned_at = now() WHERE id = 1;

-- …и сразу берёт несуществующую книгу — ошибка
INSERT INTO loans (user_id, book_id, due_at) VALUES (2, 999, now() + interval '14 days');

-- после ошибки PostgreSQL игнорирует команды до конца транзакции,
-- а COMMIT превращается в ROLLBACK
COMMIT;

-- возврат тоже не сохранился: returned_at по-прежнему пустой
SELECT id, returned_at FROM loans WHERE id = 1;
