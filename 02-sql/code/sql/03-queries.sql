-- =====================================================================
-- Запросы к «Полке» — от простых к сложным.
-- Выполняй по одному в DBeaver или psql и сравнивай результат с уроком.
-- =====================================================================

-- 1. Все книги по алфавиту
SELECT *
FROM books
ORDER BY title;

-- 2. Только нужные колонки и фильтр: книги, изданные после 2010 года, новые сверху
SELECT title, author, published_year
FROM books
WHERE published_year > 2010
ORDER BY published_year DESC;

-- 3. Поиск по части названия без учёта регистра (ILIKE — это LIKE без учёта регистра)
SELECT title, author
FROM books
WHERE title ILIKE '%код%';

-- 4. Агрегаты: сколько изданий и сколько экземпляров всего
SELECT COUNT(*)          AS editions,
       SUM(total_copies) AS copies
FROM books;

-- 5. JOIN трёх таблиц: кто какую книгу держит прямо сейчас
SELECT u.name         AS reader,
       b.title,
       l.due_at::date AS due_date
FROM loans l
JOIN users u ON u.id = l.user_id
JOIN books b ON b.id = l.book_id
WHERE l.returned_at IS NULL          -- = NULL не сработает никогда, только IS NULL
ORDER BY l.due_at;

-- 6. Просроченные выдачи и на сколько дней
SELECT u.name                              AS reader,
       u.email,
       b.title,
       current_date - l.due_at::date       AS days_overdue
FROM loans l
JOIN users u ON u.id = l.user_id
JOIN books b ON b.id = l.book_id
WHERE l.returned_at IS NULL
  AND l.due_at < now()
ORDER BY days_overdue DESC;

-- 7. GROUP BY: сколько книг на руках у каждого читателя (включая тех, у кого ноль)
SELECT u.name,
       COUNT(l.id) AS on_hands
FROM users u
LEFT JOIN loans l ON l.user_id = u.id AND l.returned_at IS NULL
GROUP BY u.id, u.name
ORDER BY on_hands DESC, u.name;

-- 8. ГЛАВНЫЙ ЗАПРОС: сколько экземпляров каждой книги свободно
SELECT b.id,
       b.title,
       b.total_copies,
       b.total_copies - COUNT(l.id) AS available
FROM books b
LEFT JOIN loans l
       ON l.book_id = b.id
      AND l.returned_at IS NULL      -- условие именно в ON!
GROUP BY b.id, b.title, b.total_copies
ORDER BY b.id;

-- 9. ЛОВУШКА: то же самое, но условие перенесли в WHERE.
--    Сравни с запросом 8: исчезли «Совершенный код» и «Java. Эффективное
--    программирование» — их брали, но уже вернули. WHERE выполняется ПОСЛЕ
--    соединения и выбрасывает их единственные строки (там returned_at заполнен).
SELECT b.id,
       b.title,
       b.total_copies,
       b.total_copies - COUNT(l.id) AS available
FROM books b
LEFT JOIN loans l ON l.book_id = b.id
WHERE l.returned_at IS NULL
GROUP BY b.id, b.title, b.total_copies
ORDER BY b.id;

-- 10. HAVING: читатели, которые за всё время брали больше двух книг
SELECT u.name,
       COUNT(*) AS total_loans
FROM users u
JOIN loans l ON l.user_id = u.id
GROUP BY u.id, u.name
HAVING COUNT(*) > 2;

-- 11. NOT EXISTS: читатели, которые ни разу ничего не брали
SELECT u.name, u.email
FROM users u
WHERE NOT EXISTS (
    SELECT 1 FROM loans l WHERE l.user_id = u.id
);

-- 12. Топ-3 самых популярных книг за всё время
SELECT b.title,
       COUNT(l.id) AS times_borrowed
FROM books b
JOIN loans l ON l.book_id = b.id
GROUP BY b.id, b.title
ORDER BY times_borrowed DESC, b.title
LIMIT 3;
