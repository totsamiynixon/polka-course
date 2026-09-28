-- =====================================================================
-- Представления (VIEW), хранимые функции и процедуры на PL/pgSQL.
-- В Oracle такой язык называется PL/SQL: синтаксис немного другой, идеи те же.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. VIEW — сохранённый запрос с именем. Ведёт себя как таблица,
--    но данных не хранит: при каждом обращении выполняется запрос внутри.
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW book_availability AS
SELECT b.id,
       b.title,
       b.author,
       b.total_copies,
       b.total_copies - COUNT(l.id) AS available
FROM books b
LEFT JOIN loans l ON l.book_id = b.id AND l.returned_at IS NULL
GROUP BY b.id;

-- Сложный запрос теперь спрятан за простым именем
SELECT title, available
FROM book_availability
WHERE available = 0;

-- ---------------------------------------------------------------------
-- 2. Функция: сколько книг сейчас на руках у читателя.
--    $$ ... $$ — это просто кавычки для длинного текста функции.
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION active_loans_count(p_user_id BIGINT)
RETURNS INT
LANGUAGE plpgsql
AS $$
DECLARE
    v_count INT;
BEGIN
    SELECT COUNT(*) INTO v_count
    FROM loans
    WHERE user_id = p_user_id
      AND returned_at IS NULL;
    RETURN v_count;
END;
$$;

-- Функцию можно вызывать прямо в SELECT
SELECT name, active_loans_count(id) AS on_hands
FROM users
ORDER BY id;

-- ---------------------------------------------------------------------
-- 3. Процедура: выдать книгу, проверив правила библиотеки прямо в базе.
--    RAISE EXCEPTION прерывает процедуру, и её изменения откатываются.
-- ---------------------------------------------------------------------
CREATE OR REPLACE PROCEDURE borrow_book(p_user_id BIGINT, p_book_id BIGINT)
LANGUAGE plpgsql
AS $$
DECLARE
    v_available BIGINT;
BEGIN
    IF active_loans_count(p_user_id) >= 3 THEN
        RAISE EXCEPTION 'У читателя % уже 3 книги', p_user_id;
    END IF;

    SELECT available INTO v_available
    FROM book_availability
    WHERE id = p_book_id;

    IF v_available IS NULL THEN
        RAISE EXCEPTION 'Книги с id % нет', p_book_id;
    ELSIF v_available = 0 THEN
        RAISE EXCEPTION 'Все экземпляры книги % выданы', p_book_id;
    END IF;

    INSERT INTO loans (user_id, book_id, due_at)
    VALUES (p_user_id, p_book_id, now() + interval '14 days');
END;
$$;

-- Глеб берёт «Spring в действии» (id = 10): получится
CALL borrow_book(5, 10);

-- Ещё раз ту же книгу: ошибка, экземпляр был один
CALL borrow_book(5, 10);

-- Анна (у неё уже 2 книги) берёт третью — можно, а четвёртую — уже нет
CALL borrow_book(2, 7);
CALL borrow_book(2, 8);
