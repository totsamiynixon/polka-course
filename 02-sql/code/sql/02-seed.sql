-- =====================================================================
-- Тестовые данные. Запускать после 01-schema.sql:
--   docker exec -i polka-db psql -U polka -d polka < sql/02-seed.sql
-- =====================================================================

-- Пароли пока заглушки: настоящие (точнее, их хэши) появятся в уроке 07.
INSERT INTO users (email, name, password, role) VALUES
    ('admin@polka.dev', 'Администратор', 'not-set', 'ADMIN'),  -- id = 1
    ('anna@polka.dev',  'Анна',          'not-set', 'USER'),   -- id = 2
    ('boris@polka.dev', 'Борис',         'not-set', 'USER'),   -- id = 3
    ('vera@polka.dev',  'Вера',          'not-set', 'USER'),   -- id = 4
    ('gleb@polka.dev',  'Глеб',          'not-set', 'USER');   -- id = 5

INSERT INTO books (title, author, published_year, total_copies) VALUES
    ('Чистый код',                           'Роберт Мартин',     2008, 2),  -- id = 1
    ('Совершенный код',                      'Стив Макконнелл',   2004, 1),  -- id = 2
    ('Java. Эффективное программирование',   'Джошуа Блох',       2018, 2),  -- id = 3
    ('Грокаем алгоритмы',                    'Адитья Бхаргава',   2016, 3),  -- id = 4
    ('Паттерны объектно-ориентированного проектирования', 'Эрих Гамма и др.', 1994, 1),  -- id = 5
    ('Рефакторинг',                          'Мартин Фаулер',     2018, 1),  -- id = 6
    ('Высоконагруженные приложения',         'Мартин Клеппман',   2017, 2),  -- id = 7
    ('Мастер и Маргарита',                   'Михаил Булгаков',   1967, 2),  -- id = 8
    ('Преступление и наказание',             'Фёдор Достоевский', 1866, 1),  -- id = 9
    ('Spring в действии',                    'Крейг Уоллс',       2022, 1);  -- id = 10

-- Даты считаем от текущего момента: так «просроченные» выдачи будут просроченными в любой день.
-- Срок выдачи — 14 дней.
INSERT INTO loans (user_id, book_id, borrowed_at, due_at, returned_at) VALUES
    (2, 1, now() - interval '3 days',  now() + interval '11 days', NULL),                        -- Анна:  «Чистый код», на руках
    (2, 4, now() - interval '20 days', now() - interval '6 days',  NULL),                        -- Анна:  «Грокаем алгоритмы», ПРОСРОЧЕНА
    (2, 3, now() - interval '60 days', now() - interval '46 days', now() - interval '50 days'),  -- Анна:  «Java. Эффективное…», вернула
    (3, 1, now() - interval '10 days', now() + interval '4 days',  NULL),                        -- Борис: «Чистый код» — второй экземпляр
    (3, 2, now() - interval '40 days', now() - interval '26 days', now() - interval '30 days'),  -- Борис: «Совершенный код», вернул
    (3, 7, now() - interval '2 days',  now() + interval '12 days', NULL),                        -- Борис: «Высоконагруженные…», на руках
    (4, 8, now() - interval '5 days',  now() + interval '9 days',  NULL),                        -- Вера:  «Мастер и Маргарита», на руках
    (4, 6, now() - interval '30 days', now() - interval '16 days', NULL);                        -- Вера:  «Рефакторинг», ПРОСРОЧЕНА
