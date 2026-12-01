# Урок 04. JDBC, JPA, Hibernate и Flyway

![От Java-объекта до строки в базе. Hibernate переводит операции с сущностями в SQL.](../illustrations/04-jpa-hibernate/cover.svg)

> **Зачем для собеседования:** «Spring/Hibernate, SQL, JDBC» стоят в требованиях почти каждой вакансии. Проблема N+1, LAZY и EAGER, жизненный цикл сущности, SQL-инъекции, миграции — одни из самых частых вопросов у джунов.
> **Время:** 3–4 часа.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

![Flyway — создаёт схему → Hibernate — сверяет отображение → Репозиторий — читает сущности.](../illustrations/04-jpa-hibernate/chto-sdelaem.svg)

- Подключим приложение к базе PostgreSQL из урока 02.
- Настроим Flyway: он сам создаст таблицы и заполнит их данными.
- Сначала поработаем с базой на «чистом» JDBC и своими глазами увидим SQL-инъекцию.
- Затем опишем таблицы Java-классами (сущностями) и будем работать через Hibernate и Spring Data JPA.
- Поймаем и исправим проблему N+1, получим `LazyInitializationException` и ещё пару ошибок, о которых любят спрашивать.

---

## Часть 1. Теория

![Java — объекты предметной области → Hibernate — формирует SQL → PostgreSQL — хранит строки.](../illustrations/04-jpa-hibernate/chast-1-teoriya.svg)

> Около часа чтения. Это самая «вопросная» тема курса — читай внимательно, лучше с перерывом.

### 1. JDBC — как Java разговаривает с базой

![Connection — соединение с БД → PreparedStatement — запрос с параметрами → ResultSet — строки результата.](../illustrations/04-jpa-hibernate/1-jdbc-kak-java-razgovarivaet-s-bazoy.svg)

База данных — отдельная программа. Чтобы Java-приложение могло отправить ей SQL-запрос и получить ответ, нужен «переводчик». Эту роль выполняет **JDBC** (Java Database Connectivity) — стандартный набор интерфейсов Java для работы с реляционными базами.

JDBC устроен так: сам Java описывает интерфейсы (`Connection`, `PreparedStatement`, `ResultSet`), а для каждой СУБД есть свой **драйвер** — библиотека, которая реализует эти интерфейсы под конкретную базу. Для PostgreSQL это `org.postgresql:postgresql`. Благодаря этому код работы с базой почти одинаковый для PostgreSQL, MySQL и Oracle — меняется только драйвер.

Вот как выглядит один запрос на «чистом» JDBC:

```java
String sql = "SELECT id, title, author FROM books WHERE author LIKE ?";

try (Connection connection = dataSource.getConnection();              // 1
     PreparedStatement statement = connection.prepareStatement(sql)) {  // 2
    statement.setString(1, "Мартин%");                                  // 3
    try (ResultSet rows = statement.executeQuery()) {                   // 4
        while (rows.next()) {                                           // 5
            long id = rows.getLong("id");
            String title = rows.getString("title");
            System.out.println(id + " " + title);
        }
    }
}                                                                        // 6
```

Разберём по шагам:

1. **`Connection`** — соединение с базой, «телефонная линия» между приложением и PostgreSQL.
2. **`PreparedStatement`** — подготовленный запрос. Знак `?` — место для параметра, значение подставим отдельно.
3. `setString(1, "Мартин%")` — подставляем значение в первый `?`. Нумерация начинается с 1.
4. **`executeQuery()`** выполняет запрос и возвращает **`ResultSet`** — результат, по которому можно идти построчно.
5. `rows.next()` переходит к следующей строке и возвращает `false`, когда строки закончились. `rows.getLong("id")` достаёт значение колонки `id` из текущей строки.
6. **try-with-resources** (`try (...)`) сам закроет `ResultSet`, `PreparedStatement` и `Connection` в конце блока, даже если вылетит исключение. Незакрытые соединения — классическая утечка: через какое-то время у базы кончатся свободные подключения, и приложение «встанет».

Много кода ради одного запроса, и всё руками. А если результат нужно превратить в объекты `Book`, придётся для каждого поля писать `book.setTitle(rows.getString("title"))`. Всё, о чём дальше, — это надстройки над JDBC, которые делают эту рутину за нас. Но на собеседовании спрашивают, как это работает внизу, поэтому в практике ты напишешь такой код сама.

### 2. Пул соединений

![Приложение — просит соединение → Пул — выдаёт свободное → close() — возврат в пул.](../illustrations/04-jpa-hibernate/2-pul-soedineniy.svg)

Открыть новое соединение с базой — долгая операция: сетевое «рукопожатие», проверка пароля, выделение памяти на стороне базы. Это десятки миллисекунд, а сам запрос часто выполняется за одну. Открывать соединение на каждый запрос — всё равно что вызывать такси, ехать сто метров и отпускать машину.

Поэтому приложение держит **пул соединений** — несколько заранее открытых соединений, как такси, дежурящих у подъезда. Нужен запрос — берёшь свободное соединение из пула, выполняешь, **возвращаешь обратно**. Метод `connection.close()` в этом случае не рвёт соединение, а возвращает его в пул.

В Spring Boot пул — это библиотека **HikariCP**, и создаётся он сам. Строчка `HikariPool-1 - Start completed.` в логе при запуске — это он. В коде пул прячется за интерфейсом **`DataSource`** («источник соединений»): мы просим у него соединение и не думаем, откуда оно взялось.

### 3. SQL-инъекция и почему нужен PreparedStatement

![SQL с параметром — структура запроса задана → Привязка значения — данные переданы отдельно → База — сравнивает значение.](../illustrations/04-jpa-hibernate/3-sql-in-ektsiya-i-pochemu-nuzhen-preparedstatement.svg)

Представь форму входа: пользователь вводит email, а мы ищем его в базе. Самый «очевидный» способ — склеить SQL из строк:

```java
String sql = "SELECT * FROM users WHERE email = '" + email + "'";
```

Нормальный пользователь введёт `anna@polka.dev`, и получится правильный запрос. А злоумышленник введёт вот такую строку: `' OR '1'='1`. Посмотри, что получится после склейки:

```sql
SELECT * FROM users WHERE email = '' OR '1'='1'
```

Кавычка из ввода закрыла строку, а дальше пошёл кусок SQL, который написал злоумышленник: «ИЛИ один равно одному». Это условие истинно для любой строки, и запрос вернёт **всех пользователей**. Это и есть **SQL-инъекция** — одна из самых известных и опасных уязвимостей. Вместо чтения можно подставить и `DROP TABLE`.

**Как защищаться.** `PreparedStatement` с `?` отправляет базе **текст запроса и значения раздельно**. База сначала разбирает структуру запроса, а значение подставляет уже как **данные**, а не как часть SQL. Даже если в значении есть кавычки и `OR`, это просто странный email, которого нет в базе.

В практике ты запустишь оба варианта: склейка найдёт 5 пользователей (всех), `PreparedStatement` — 0.

**Правило на всю жизнь:** никогда не склеивай SQL с данными, пришедшими снаружи. Параметры — только через `?` в JDBC или через `:имя` в JPQL и JdbcClient.

### 4. ORM, JPA, Hibernate, Spring Data JPA

![JPA — контракт ORM. Hibernate — реализует контракт. Spring Data JPA — создаёт репозитории.](../illustrations/04-jpa-hibernate/4-orm-jpa-hibernate-spring-data-jpa.svg)

Мы пишем на Java и думаем объектами: у книги есть название, у выдачи — читатель и книга. А база хранит таблицы и номера. Постоянно переводить одно в другое вручную (как в шаге 5 про JDBC) скучно, долго и чревато ошибками.

**ORM** (Object-Relational Mapping, объектно-реляционное отображение) — технология, которая делает этот перевод за нас: строка таблицы ↔ объект Java. Мы пишем `loans.save(loan)` или `book.getTitle()`, а SQL генерируется сам.

Теперь три названия, которые путают все новички, а на собеседовании спрашивают почти всегда. Посмотри, как они стоят друг над другом:

```
Твой код:           loans.findActiveByUser(2L)
                          │
Spring Data JPA  — пишешь интерфейс, реализацию Spring создаёт сам
                          │
JPA              — стандарт: аннотации @Entity, @Id и интерфейс EntityManager
                          │
Hibernate        — реализация стандарта: генерирует SQL и превращает строки в объекты
                          │
JDBC → драйвер PostgreSQL → база данных
```

| | Что это | Аналогия |
|---|---|---|
| **JPA** (Jakarta Persistence API) | **Спецификация** — описание того, как должна работать ORM: набор аннотаций и интерфейсов. Кода, который что-то делает, в ней нет | Стандарт розетки |
| **Hibernate** | **Реализация** JPA — библиотека, которая реально генерирует SQL | Конкретный прибор, который включается в эту розетку |
| **Spring Data JPA** | **Надстройка** Spring над JPA: избавляет от шаблонного кода, репозитории пишутся как интерфейсы | Удлинитель с удобными кнопками |

Зачем нужен стандарт, если все и так используют Hibernate? Код, написанный на аннотациях JPA, не привязан к Hibernate: теоретически реализацию можно поменять (например, на EclipseLink), не переписывая сущности. На практике почти всегда Hibernate.

### 5. Сущность: Java-класс, который связан с таблицей

![Book — класс с @Entity. books — таблица в БД. @Id — поле первичного ключа.](../illustrations/04-jpa-hibernate/5-sushchnost-java-klass-kotoryy-svyazan-s-tablitsey.svg)

**Сущность** (entity) — класс, объекты которого Hibernate умеет сохранять в таблицу и загружать из неё. Один объект — одна строка. Разберём на выдаче:

```java
@Entity                                                  // 1
@Table(name = "loans")                                   // 2
public class Loan {

    @Id                                                  // 3
    @GeneratedValue(strategy = GenerationType.IDENTITY)  // 4
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false) // 5
    @JoinColumn(name = "user_id")                        // 6
    private User user;

    private LocalDateTime borrowedAt;                    // 7

    protected Loan() {}                                  // 8
}
```

1. `@Entity` — «это сущность, Hibernate, следи за ней».
2. `@Table(name = "loans")` — в какой таблице хранятся объекты. Без неё Hibernate взял бы имя класса.
3. `@Id` — это поле — первичный ключ.
4. `@GeneratedValue(strategy = IDENTITY)` — значение ключа выдаёт база (наш `BIGSERIAL`). До сохранения `id` у нового объекта равен `null`, после сохранения Hibernate заполнит его сам.
5. `@ManyToOne` — «много выдач относятся к одному читателю». В Java это поле типа `User`, то есть сразу объект, а не номер. Про `fetch = LAZY` — ниже.
6. `@JoinColumn(name = "user_id")` — в таблице связь хранится в колонке `user_id` (внешний ключ).
7. Обычные поля превращаются в колонки. Spring Boot сам переводит имена из «верблюжьей» записи в «змеиную»: `borrowedAt` → `borrowed_at`, `totalCopies` → `total_copies`.
8. **Конструктор без параметров обязателен.** Hibernate, загружая строку из базы, сначала создаёт пустой объект, а потом заполняет его поля. Он может быть `protected`, чтобы в обычном коде им не пользовались.

Ещё два правила. Класс сущности **не должен быть `final`**: Hibernate создаёт его наследников-«заглушки» для ленивой загрузки (об этом дальше). Enum храним через **`@Enumerated(EnumType.STRING)`**, то есть текстом `'ADMIN'`. По умолчанию Hibernate сохранил бы порядковый номер (`0`, `1`), и если кто-то когда-нибудь добавит новое значение в середину enum, все сохранённые роли «съедут».

### 6. Связи между сущностями и ленивая загрузка

![Loan — загружена выдача → Ссылка на Book — ленивый объект → Чтение названия — догрузка при необходимости.](../illustrations/04-jpa-hibernate/6-svyazi-mezhdu-sushchnostyami-i-lenivaya-zagruzka.svg)

Какие бывают связи:

| Аннотация | Пример | Загрузка по умолчанию |
|---|---|---|
| `@ManyToOne` | много выдач → один читатель | **EAGER** |
| `@OneToMany` | один читатель → много выдач | LAZY |
| `@ManyToMany` | книги ↔ жанры (через таблицу-связку) | LAZY |
| `@OneToOne` | пользователь → профиль | **EAGER** |

Что значит «загрузка»? Когда мы загружаем выдачу из базы, нужно ли сразу загружать и её читателя?

- **EAGER** («жадно») — да, сразу, тем же или соседним запросом.
- **LAZY** («лениво») — нет. Вместо настоящего читателя Hibernate положит в поле `user` **прокси** — объект-заглушку, у которой известен только `id`. Настоящий запрос к базе уйдёт в момент, когда ты впервые обратишься к данным: `loan.getUser().getName()`.

Представь заглушку как закрытую коробку с наклейкой «читатель №2». Пока ты не открыла коробку, Hibernate не тратит время на загрузку. Открыла — Hibernate идёт в базу за содержимым.

Хорошая практика — **ставить LAZY везде**, а там, где связь реально нужна, загружать её явно (`join fetch`, о нём ниже). EAGER незаметно подтягивает лишние данные во все запросы, даже когда они не нужны. Поэтому в «Полке» мы пишем `@ManyToOne(fetch = FetchType.LAZY)` явно: по умолчанию там EAGER.

### 7. Persistence context: Hibernate ведёт «блокнот» объектов

![Загрузка — объект в контексте → Правка поля — Hibernate видит изменение → Flush — SQL UPDATE.](../illustrations/04-jpa-hibernate/7-persistence-context-hibernate-vedet-bloknot-ob-ektov.svg)

Внутри одной транзакции у Hibernate есть **persistence context** (контекст постоянства). Представь его как блокнот: Hibernate записывает туда каждый объект, который загрузил из базы или сохранил, и следит за ним до конца транзакции.

У сущности четыре состояния:

- **transient** (временная) — создана через `new`, база о ней ничего не знает;
- **managed** (управляемая) — загружена или сохранена в текущей транзакции, Hibernate за ней следит;
- **detached** (отсоединённая) — транзакция закончилась, объект есть, но слежки больше нет;
- **removed** (удалённая) — помечена на удаление, в базе её сотрут при коммите.

Из «блокнота» вытекают две важные особенности.

**1. Dirty checking — Hibernate сам сохраняет изменения.** Если в транзакции ты поменяла поле managed-сущности, при коммите Hibernate сам заметит разницу и выполнит `UPDATE`. Вызывать `save()` не нужно:

```java
@Transactional
public void returnBook(Long loanId) {
    Loan loan = loans.findById(loanId).orElseThrow();  // loan — managed
    loan.markReturned(LocalDateTime.now());           // просто меняем поле
}   // при коммите Hibernate сам выполнит UPDATE loans SET returned_at = ...
```

Это спрашивают как «что такое dirty checking». Мы воспользуемся этим в уроке 05.

**2. Кэш первого уровня.** Если внутри одной транзакции запросить один и тот же объект дважды, второй раз Hibernate не пойдёт в базу: достанет объект из «блокнота». В практике ты увидишь это вживую. Анну, загруженную на одном шаге песочницы, Hibernate на следующем шаге уже не запрашивает повторно.

### 8. Проблема N+1

![В песочнице урока обход выдач с ленивыми связями выполняет 10 запросов. JOIN FETCH загружает те же данные одним запросом.](../illustrations/04-jpa-hibernate/8-problema-n-1.svg)

Самый частый вопрос про Hibernate на собеседованиях. Берём все выдачи и для каждой печатаем имя читателя и название книги:

```java
List<Loan> all = loans.findAll();          // 1 запрос: SELECT * FROM loans
for (Loan loan : all) {
    loan.getUser().getName();              // открываем «коробку» читателя → ещё запрос
    loan.getBook().getTitle();             // открываем «коробку» книги → ещё запрос
}
```

Связи ленивые, поэтому каждое обращение к `getUser()` и `getBook()` — отдельный поход в базу. Получается **1 запрос за списком + N запросов за связями**, отсюда название. В «Полке» на 8 выдачах вышло **10 запросов**. На тысяче выдач было бы около двух тысяч, и страница открывалась бы несколько секунд. При этом код выглядит совершенно невинно — поэтому проблема и коварная.

Как лечить:

- **`join fetch`** в JPQL — загрузить связи тем же запросом:
  ```java
  @Query("select l from Loan l join fetch l.book join fetch l.user")
  ```
  Hibernate сделает **один** SQL-запрос с двумя `JOIN` и сразу заполнит и выдачи, и читателей, и книги. В «Полке» вместо 10 запросов стал 1.
- **`@EntityGraph`** на методе репозитория — то же самое, но аннотацией.
- **Выборка сразу в DTO или проекцию** — достать только нужные колонки одним запросом.
- Настройка **`hibernate.default_batch_fetch_size`** — подгружать связи пачками: не 1 + N, а 1 + N/размер пачки.

Как заметить N+1: включить вывод SQL в лог (мы это сделаем) и посмотреть, сколько запросов уходит на одно действие.

### 9. LazyInitializationException и настройка open-in-view

![Сессия закрыта — выдача покинула контекст → Ленивая связь — данных ещё нет → Исключение — загрузить их уже нельзя.](../illustrations/04-jpa-hibernate/9-lazyinitializationexception-i-nastroyka-open-in-view.svg)

Помнишь «коробку» ленивой связи? Открыть её можно только пока транзакция жива: Hibernate ходит за содержимым через открытое соединение. Если транзакция уже закончилась, а ты обращаешься к ленивой связи, получишь:

```
org.hibernate.LazyInitializationException: Could not initialize proxy [dev.polka.domain.User#2] - no session
```

Дословно: «не могу загрузить заглушку для читателя №2 — сессии нет». Решение — загружать всё нужное **внутри** транзакции, в сервисе, например через `join fetch`. Тогда к моменту выхода из транзакции «коробки» уже открыты.

В Spring Boot есть настройка `spring.jpa.open-in-view`, по умолчанию она **включена**. Она держит соединение с базой открытым до конца обработки HTTP-запроса, поэтому ленивые связи «магически» загружаются даже в контроллере и при формировании ответа. Звучит удобно, но так прячутся проблемы N+1, а соединения заняты дольше, чем нужно. При нагрузке это приводит к нехватке соединений в пуле. Поэтому мы её **выключаем**: `open-in-view: false`. Все данные загружаем явно в сервисе.

### 10. Репозитории Spring Data JPA

![Интерфейс — JpaRepository → Spring Data — реализация при старте → Метод — поиск книги по id.](../illustrations/04-jpa-hibernate/10-repozitorii-spring-data-jpa.svg)

Как с помощью Spring Data получить данные из базы? Пишем **интерфейс**, наследуем его от `JpaRepository<Сущность, ТипId>` — и всё:

```java
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
}
```

Реализацию этого интерфейса Spring создаёт **сам** при запуске приложения. Из `JpaRepository` бесплатно достаются `findById`, `findAll`, `save`, `delete`, `count`, постраничный вывод и сортировка.

Свои запросы можно описать тремя способами.

**1. Метод по имени (derived query).** Spring разбирает название метода на части и сам строит SQL:

```java
long countByUserIdAndReturnedAtIsNull(Long userId);
//   count  By  UserId       And  ReturnedAt IsNull
//   ↓          ↓                 ↓
// SELECT count(*) FROM loans WHERE user_id = ? AND returned_at IS NULL
```

Ключевые слова: `find…By`, `count…By`, `exists…By`, `And`, `Or`, `IsNull`, `Containing`, `IgnoreCase`, `OrderBy…Desc`. Удобно для простых условий. Когда имя становится длиннее строки, лучше перейти к `@Query`.

**2. JPQL** — язык запросов JPA. Похож на SQL, но оперирует **сущностями и их полями**, а не таблицами и колонками:

```java
@Query("select l from Loan l join fetch l.book where l.user.id = :userId and l.returnedAt is null")
List<Loan> findActiveByUser(@Param("userId") Long userId);
```

Здесь `Loan` — имя класса, `l.returnedAt` — поле Java, а не колонка `returned_at`. `:userId` — именованный параметр, значение подставится из аргумента с `@Param("userId")`. Hibernate сам переведёт JPQL в SQL для конкретной базы.

**3. Нативный SQL** — обычный SQL, как в DBeaver. Нужен для сложных запросов или возможностей конкретной СУБД (например, `ILIKE` в PostgreSQL):

```java
@Query(value = "SELECT ... FROM books b LEFT JOIN loans l ...", nativeQuery = true)
Page<BookAvailability> search(@Param("query") String query, Pageable pageable);
```

**Проекция** (`BookAvailability`) — интерфейс с геттерами, в который Spring раскладывает колонки результата по именам. Она нужна, когда результат — не сущность целиком, а набор данных: например, книга плюс вычисленное число свободных экземпляров.

### 11. Когда что использовать

![JPA — операции с сущностями. JDBC — точный контроль SQL. Проекция — нужные поля отчёта.](../illustrations/04-jpa-hibernate/11-kogda-chto-ispol-zovat.svg)

| Инструмент | Когда |
|---|---|
| **Spring Data JPA** (методы репозитория) | Обычная работа с сущностями: найти, сохранить, изменить |
| **JPQL или нативный SQL в `@Query`** | Сложные выборки, отчёты, оптимизация конкретных запросов |
| **JdbcClient / JdbcTemplate** (урок 05) | Отчёты и массовые операции, где сущности не нужны; полный контроль над SQL |
| **Чистый JDBC** | Руками почти никогда. Но нужно понимать, что всё остальное работает поверх него |

### 12. Миграции и Flyway

![V1 — создание схемы → V2 — начальные записи → История Flyway — версии и контрольные суммы.](../illustrations/04-jpa-hibernate/12-migratsii-i-flyway.svg)

Представь: ты добавила в таблицу книг колонку `isbn` у себя на ноутбуке, руками через DBeaver. Коллега забрал твой код — а у него колонки нет, приложение падает. На сервере её тоже нет. Через месяц никто не помнит, какие изменения в каком порядке делали в базе и на каком сервере что уже применено.

**Миграции** решают эту проблему. Каждое изменение схемы — отдельный SQL-файл с номером версии. Файлы лежат в Git **рядом с кодом**, поэтому вместе с новым кодом приходят и нужные изменения базы:

```
src/main/resources/db/migration/
├── V1__init.sql            ← создаём таблицы
├── V2__seed.sql            ← тестовые данные
└── V3__set_passwords.sql   ← появится в уроке 07
```

**Flyway** — инструмент, который применяет миграции. При каждом старте приложения он:

1. Смотрит в служебную таблицу `flyway_schema_history`, какие версии уже применены к этой базе.
2. Выполняет по порядку только **новые** файлы.
3. Записывает каждую выполненную миграцию в историю вместе с её **контрольной суммой** — «отпечатком» содержимого файла.

Отсюда главное правило: **уже применённую миграцию менять нельзя.** Flyway пересчитает отпечаток, заметит подмену и остановит приложение, чтобы на разных базах не оказалась разная схема. Нужны изменения — пишешь новый файл `V4__...`.

Имя файла важно: `V` + номер версии + **два** подчёркивания + описание + `.sql`. С одним подчёркиванием Flyway файл не увидит.

**Настройка `ddl-auto`** решает, может ли Hibernate сам менять схему базы:

| Значение | Что делает Hibernate |
|---|---|
| `create` / `create-drop` | Пересоздаёт таблицы при старте (данные пропадают!) |
| `update` | Пытается дописать недостающие таблицы и колонки |
| `validate` | Только **проверяет**, что сущности совпадают с таблицами |
| `none` | Ничего не делает |

С Flyway ставим **`validate`**: схемой управляют миграции, а Hibernate при старте проверяет, что сущности с ней совпадают. Если нет, приложение не запустится, и ошибку увидишь ты, а не пользователь. `update` для реальных проектов опасен: колонки он не удаляет, данные не переносит и может сделать неожиданные изменения.

### 13. Flyway или Liquibase

![Flyway — версии SQL-файлов. Liquibase — наборы изменений в changelog.](../illustrations/04-jpa-hibernate/13-flyway-ili-liquibase.svg)

Liquibase встречается в вакансиях так же часто, как Flyway. Задача у них одна — версионированные изменения схемы, а подход разный:

| | Flyway | Liquibase |
|---|---|---|
| Формат | Обычные SQL-файлы `V1__...sql` | «Changelog» в XML, YAML или SQL |
| Порог входа | Ниже: пишешь просто SQL | Выше: свой формат описания изменений |
| Откат изменений | В бесплатной версии — только новой миграцией | Есть команды отката (rollback) |
| Разные СУБД | SQL пишется под конкретную базу | Один changelog → SQL под разные базы |

Та же таблица книг в Liquibase (формат YAML) выглядела бы так:

```yaml
databaseChangeLog:
  - changeSet:
      id: 1
      author: polka
      changes:
        - createTable:
            tableName: books
            columns:
              - column: { name: id, type: BIGSERIAL, constraints: { primaryKey: true } }
              - column: { name: title, type: VARCHAR(255), constraints: { nullable: false } }
```

На собеседовании достаточно сказать: *«В проекте использовала Flyway. С Liquibase не работала, но знаю, что это та же идея — версионированные миграции, только в формате changelog и с поддержкой отката».*

---

## Часть 2. Практика

![Подключение — приложение видит БД → Миграции — появились таблицы → Песочницы — сравниваем SQL и JPA.](../illustrations/04-jpa-hibernate/chast-2-praktika.svg)

### Шаг 0. Ветка под урок

![main — перейти в основную ветку → git pull — забрать изменения → lesson-04-jpa — создать ветку урока.](../illustrations/04-jpa-hibernate/shag-0-vetka-pod-urok.svg)

```bash
git switch main && git pull  # перейти на main и при успехе забрать изменения с GitHub
git switch -c lesson-04-jpa  # создать от main ветку этого урока и перейти в неё
```

### Шаг 1. Зависимости

![JDBC-драйвер — подключение. Data JPA — работа с сущностями. Flyway — версионирование схемы.](../illustrations/04-jpa-hibernate/shag-1-zavisimosti.svg)

Добавь в `pom.xml` внутрь блока `<dependencies>` четыре зависимости. 📋 **Можно скопировать** ([готовый pom](code/pom.xml)):

```xml
<!-- Spring Data JPA + Hibernate: работа с БД через Java-объекты -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>

<!-- Flyway: миграции схемы. Второй артефакт — поддержка именно PostgreSQL -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-flyway</artifactId>
</dependency>
<dependency>
    <groupId>org.flywaydb</groupId>
    <artifactId>flyway-database-postgresql</artifactId>
</dependency>

<!-- JDBC-драйвер PostgreSQL: нужен только при запуске -->
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
</dependency>
```

После изменения `pom.xml` IDEA покажет в углу редактора значок **Load Maven Changes** (маленький слон с синей стрелкой). Нажми его, чтобы IDEA скачала новые библиотеки. Или: правый клик по `pom.xml` → **Maven → Reload project**.

### Шаг 2. Чистая база для Flyway

![База для урока — пустая схема → Старт приложения — Flyway выполняет V1 → Таблицы — готовы к заполнению.](../illustrations/04-jpa-hibernate/shag-2-chistaya-baza-dlya-flyway.svg)

В базе остались таблицы из урока 02, которые мы создали руками. Если запустить Flyway поверх них, приложение упадёт с такой ошибкой:

```
Found non-empty schema(s) "public" but no schema history table.
Use baseline() or set baselineOnMigrate to true to initialize the schema history table.
```

Перевод: «в базе уже есть таблицы, но нет моей истории миграций». Flyway видит таблицы, которые создавал не он, и не знает, в каком они состоянии, поэтому отказывается их трогать. Начнём с чистой базы. С этого момента схемой управляет только Flyway:

```bash
docker compose down -v      # остановить и удалить данные (-v)
docker compose up -d        # запустить заново — база пустая
```

> Без Docker: в pgAdmin удали базу `polka` (правый клик → Delete) и создай заново второй командой из `00-create-database.sql`.

### Шаг 3. Настройки подключения

![datasource.url — куда подключаться. ddl-auto — validate. open-in-view — false.](../illustrations/04-jpa-hibernate/shag-3-nastroyki-podklyucheniya.svg)

Замени содержимое `src/main/resources/application.yml`. 📋 **Можно скопировать** ([готовый файл](code/src/main/resources/application.yml)), но прочитай комментарии: про `ddl-auto` и `open-in-view` спрашивают.

```yaml
spring:
  application:
    name: polka

  datasource:                        # куда подключаться — те же данные, что в docker-compose.yml
    url: jdbc:postgresql://localhost:5432/polka
    username: polka
    password: polka

  jpa:
    open-in-view: false              # всё нужное загружаем в сервисе, а не «лениво» по дороге в браузер
    hibernate:
      ddl-auto: validate             # схему меняет только Flyway, Hibernate лишь сверяет
    properties:
      hibernate:
        format_sql: true             # печатать SQL красиво, с переносами

logging:
  level:
    org.hibernate.SQL: debug         # показывать в логе каждый SQL-запрос Hibernate

server:
  port: 8080

polka:
  greeting: "Привет, %s! Добро пожаловать на Полку."
```

`jdbc:postgresql://localhost:5432/polka` — это **JDBC URL**, «адрес» базы: протокол `jdbc`, драйвер `postgresql`, компьютер `localhost`, порт `5432` и имя базы `polka`.

Строка `org.hibernate.SQL: debug` включает вывод в лог всех SQL-запросов, которые генерирует Hibernate. Без неё не увидеть проблему N+1.

### Шаг 4. Миграции

![V1__init.sql — создать таблицы → V2__seed.sql — добавить данные → Повторный запуск — версии уже применены.](../illustrations/04-jpa-hibernate/shag-4-migratsii.svg)

Создай папку `src/main/resources/db/migration` и два файла. 📋 **Можно скопировать**: схему ты уже набирала руками в уроке 02.

- `V1__init.sql` — схема из `sql/01-schema.sql` урока 02, **без строк `DROP TABLE`**: Flyway выполняет миграцию один раз, удалять ещё нечего. [Готовый файл](code/src/main/resources/db/migration/V1__init.sql).
- `V2__seed.sql` — данные из `sql/02-seed.sql` без изменений. [Готовый файл](code/src/main/resources/db/migration/V2__seed.sql).

Проверь имена: `V1__init.sql` — буква `V`, цифра, **два** подчёркивания.

**Сверка рабочего дерева после шага 4** · ветка `lesson-04-jpa`

```text
polka/
├── pom.xml                                              шаг 1 · зависимости
└── src/main/resources/
    ├── application.yml                                  шаг 3 · подключение
    └── db/migration/
        ├── V1__init.sql                                 шаг 4
        └── V2__seed.sql                                 шаг 4
```

В корневой `sql/` лежат упражнения урока 02. Flyway читает миграции из `src/main/resources/db/migration/`. На шаге 2 пересоздаётся база, расположение файлов проекта сохраняется.

### Шаг 5. Сущности

![User — читатель. Loan — ссылки на User и Book. Book — издание.](../illustrations/04-jpa-hibernate/shag-5-sushchnosti.svg)

Создай пакет `dev.polka.domain` и четыре класса ([готовые файлы](code/src/main/java/dev/polka/domain)).

⌨️ **Набери руками.** Аннотации сущностей — основа всей работы с Hibernate. **Геттеры не набирай:** поставь курсор внутрь класса → `Alt+Insert` → **Getter** → выбери все поля → OK. IDEA сгенерирует их сама.

Аннотации импортируй из пакета **`jakarta.persistence`** — это стандарт JPA. Если IDEA предлагает несколько вариантов импорта, выбирай его.

```java
// Role.java — роль пользователя, в БД хранится текстом: 'USER' или 'ADMIN'
public enum Role {
    USER,
    ADMIN
}
```

```java
// User.java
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

    // Hibernate создаёт объект через пустой конструктор, а потом заполняет поля из строки БД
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

    // + геттеры (Alt+Insert → Getter)
}
```

```java
// Book.java — поле publishedYear Spring сам сопоставит с колонкой published_year
@Entity
@Table(name = "books")
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String author;
    private Integer publishedYear; // Integer, а не int: год может быть неизвестен (NULL в БД)
    private int totalCopies;

    protected Book() {
    }

    public Book(String title, String author, Integer publishedYear, int totalCopies) {
        this.title = title;
        this.author = author;
        this.publishedYear = publishedYear;
        this.totalCopies = totalCopies;
    }

    // + геттеры
}
```

Почему `Integer publishedYear`, а не `int`? Примитив `int` не может быть `null`, а в базе год может быть `NULL`. Hibernate не смог бы положить «пустоту» в `int`.

```java
// Loan.java — выдача: кто, какую книгу, когда взял и когда вернул
@Entity
@Table(name = "loans")
public class Loan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Много выдач → один читатель. В таблице это колонка user_id, а в Java — сразу объект User.
    // LAZY: читатель загрузится, только когда к нему обратятся (по умолчанию у @ManyToOne — EAGER)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id")
    private Book book;

    private LocalDateTime borrowedAt;
    private LocalDateTime dueAt;
    private LocalDateTime returnedAt; // null — книга ещё на руках

    protected Loan() {
    }

    public Loan(User user, Book book, LocalDateTime borrowedAt, LocalDateTime dueAt) {
        this.user = user;
        this.book = book;
        this.borrowedAt = borrowedAt;
        this.dueAt = dueAt;
    }

    public boolean isActive() {
        return returnedAt == null;
    }

    public boolean isOverdue(LocalDateTime now) {
        return isActive() && now.isAfter(dueAt);
    }

    // + геттеры
}
```

Заметь: у сущностей **нет сеттеров**. Поля меняются только через осмысленные методы (в следующем уроке появятся `book.update(...)` и `loan.markReturned(now)`). Так объект не может оказаться в странном состоянии — например, с выдачей без книги. Это **инкапсуляция**, её обязательно спросят в вопросах про ООП, и это хороший пример из твоего проекта.

### Шаг 6. Репозитории

![BookRepository — контракт → Spring Data — создаёт реализацию → findById — Optional с результатом.](../illustrations/04-jpa-hibernate/shag-6-repozitorii.svg)

Создай пакет `dev.polka.repository` ([готовые файлы](code/src/main/java/dev/polka/repository)).

⌨️ **Набери руками** `UserRepository` и `LoanRepository`. В них три способа писать запросы, их спрашивают:

```java
// UserRepository.java — реализацию интерфейса Spring Data напишет сам
public interface UserRepository extends JpaRepository<User, Long> {

    // Метод по имени: Spring разберёт название и построит SELECT ... FROM users WHERE email = ?
    Optional<User> findByEmail(String email);
}
```

`JpaRepository<User, Long>` — «репозиторий для сущности `User`, у которой `id` типа `Long`». `Optional<User>` — пользователь может и не найтись, и `Optional` честно об этом говорит, вместо того чтобы вернуть `null`.

```java
// LoanRepository.java
public interface LoanRepository extends JpaRepository<Loan, Long> {

    // Методы по имени. Spring понимает, что userId — это поле id внутри поля user
    long countByUserIdAndReturnedAtIsNull(Long userId);

    long countByBookIdAndReturnedAtIsNull(Long bookId);

    // JPQL: запрос по сущностям и полям (Loan, l.book), а не по таблицам.
    // join fetch — загрузить книгу и читателя тем же запросом
    @Query("""
            select l from Loan l
            join fetch l.book
            join fetch l.user
            where l.user.id = :userId and l.returnedAt is null
            order by l.dueAt
            """)
    List<Loan> findActiveByUser(@Param("userId") Long userId);

    // Только для эксперимента с N+1 в JpaPlayground. В уроке 05 удалим.
    @Query("select l from Loan l join fetch l.book join fetch l.user order by l.id")
    List<Loan> findAllWithBookAndUser();
}
```

`"""` — это **текстовый блок** (text block) Java: многострочная строка, удобно для длинных запросов.

⌨️ **Набери руками** проекцию — это просто интерфейс с геттерами:

```java
// BookAvailability.java — Spring разложит колонки результата по геттерам с теми же именами
public interface BookAvailability {
    Long getId();
    String getTitle();
    String getAuthor();
    Integer getPublishedYear();
    int getTotalCopies();
    long getAvailable(); // вычисляемая колонка: сколько экземпляров свободно
}
```

`BookRepository`: ⌨️ **аннотацию и сигнатуру метода набери руками**, а 📋 **SQL внутри можно скопировать** из [готового файла](code/src/main/java/dev/polka/repository/BookRepository.java). Это твой «главный запрос» из урока 02, только с поиском и постраничным выводом:

```java
public interface BookRepository extends JpaRepository<Book, Long> {

    @Query(value = """
            SELECT b.id AS id, b.title AS title, b.author AS author,
                   b.published_year AS publishedYear, b.total_copies AS totalCopies,
                   b.total_copies - COUNT(l.id) AS available
            FROM books b
            LEFT JOIN loans l ON l.book_id = b.id AND l.returned_at IS NULL
            WHERE b.title ILIKE '%' || :query || '%' OR b.author ILIKE '%' || :query || '%'
            GROUP BY b.id
            ORDER BY b.title
            """,
            countQuery = "...",  // отдельный запрос «сколько всего книг нашлось» — нужен для Page
            nativeQuery = true)  // запрос уходит в PostgreSQL как есть, на обычном SQL
    Page<BookAvailability> search(@Param("query") String query, Pageable pageable);
}
```

Разберём незнакомое:

- `AS publishedYear` — псевдонимы колонок совпадают с именами геттеров проекции. Так Spring понимает, какую колонку в какой геттер положить.
- `'%' || :query || '%'` — `||` в PostgreSQL склеивает строки. Получается «содержит текст запроса», и склейка происходит внутри базы, а сам `:query` — параметр. Инъекции тут нет.
- `Pageable` — «какую страницу и какого размера вернуть». `Page` — страница результата плюс общее число найденных книг и страниц. Чтобы посчитать «всего», Spring выполнит `countQuery`.

### Шаг 7. Песочница на чистом JDBC

![DataSource — получить соединение → Параметр — привязать к запросу → ResultSet — прочитать найденные строки.](../illustrations/04-jpa-hibernate/shag-7-pesochnitsa-na-chistom-jdbc.svg)

Нам пока негде вызвать репозитории: контроллеров для них ещё нет. Поэтому сделаем «песочницы» — классы, которые выполнятся один раз при старте приложения и напечатают результат в лог.

Создай пакет `dev.polka.playground` и класс [`JdbcPlayground`](code/src/main/java/dev/polka/playground/JdbcPlayground.java). Он реализует интерфейс **`CommandLineRunner`**: Spring вызовет его метод `run` сразу после запуска приложения.

⌨️ **Набери руками** первую часть — работу с `Connection`, `PreparedStatement` и `ResultSet`. Её спрашивают дословно: «как выполнить запрос на чистом JDBC?»

```java
@Component
@Order(1) // запустится раньше JpaPlayground
public class JdbcPlayground implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(JdbcPlayground.class);

    private final DataSource dataSource; // пул соединений HikariCP, его создал Spring Boot

    public JdbcPlayground(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(String... args) throws SQLException {
        String sql = "SELECT id, title, author FROM books WHERE author LIKE ? ORDER BY title";

        // try-with-resources закроет всё само и вернёт соединение в пул
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, "Мартин%");   // вместо первого ? подставится значение

            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {            // идём по строкам результата
                    log.info("  #{} «{}» — {}",
                            rows.getLong("id"), rows.getString("title"), rows.getString("author"));
                }
            }
        }

        // ... часть 2: SQL-инъекция
    }
}
```

`Logger` — «журнал» приложения: `log.info(...)` печатает строку в консоль с датой и именем класса. `{}` в тексте — места для параметров. Подробнее про логи — в уроке 05.

📋 **Вторую часть можно скопировать** из [готового файла](code/src/main/java/dev/polka/playground/JdbcPlayground.java). Это демонстрация SQL-инъекции: тот же поиск пользователя, сначала склейкой строк, потом через `PreparedStatement`. Прочитай её.

Запусти приложение. Сначала в логе видно, как Flyway создаёт схему:

```
Migrating schema "public" to version "1 - init"
Migrating schema "public" to version "2 - seed"
Successfully applied 2 migrations to schema "public", now at version v2
```

Затем результат песочницы:

```
===== JDBC 1. Книги авторов по имени «Мартин…» — PreparedStatement
  #7 «Высоконагруженные приложения» — Мартин Клеппман
  #6 «Рефакторинг» — Мартин Фаулер
===== JDBC 2. SQL-инъекция: почему нельзя склеивать SQL из строк
  Склеенный запрос: SELECT email FROM users WHERE email = '' OR '1'='1'
  Склейка строк нашла пользователей: 5 — всех до одного!
  PreparedStatement нашёл пользователей: 0 — ввод остался просто текстом
```

Посмотри на склеенный запрос в логе — это именно то, что разбиралось в теории. Одна и та же «хитрая» строка в первом случае вскрыла всю таблицу, а во втором осталась безобидным текстом.

### Шаг 8. Песочница на JPA и проблема N+1

![findAll — выдачи без деталей. Обход связей — сосчитать SELECT. join fetch — сверить число запросов.](../illustrations/04-jpa-hibernate/shag-8-pesochnitsa-na-jpa-i-problema-n-1.svg)

Создай [`JpaPlayground`](code/src/main/java/dev/polka/playground/JpaPlayground.java). 📋 **Можно скопировать** — это временный код для экспериментов, в уроке 05 мы его удалим. Песочница делает похожие вещи через репозитории и специально устраивает N+1.

Обрати внимание на аннотацию `@Transactional(readOnly = true)` над методом `run`: весь метод выполняется в одной транзакции «только для чтения». Без неё ленивые связи загрузить не получится — это мы проверим в эксперименте. Подробно про `@Transactional` — в уроке 05.

Перезапусти приложение и посмотри в лог:

```
===== 1. Сколько книг в базе: 10
===== 2. Читатель по email (метод по имени)
  Анна — USER
===== 3. Каталог: свободные экземпляры (нативный SQL из урока 02)
  Java. Эффективное программирование: свободно 2 из 2
  ...
  Чистый код: свободно 0 из 2
===== 4. Сколько книг на руках у Анны: 2
===== 5. Проблема N+1: все выдачи через findAll()
  Анна → Чистый код
  ...
===== 6. То же самое без N+1: join fetch
```

Теперь главное — **посчитай SQL-запросы**. Каждый запрос в логе начинается со строки `org.hibernate.SQL`. Посчитай их между строками «===== 5» и «===== 6», а потом после «===== 6». У меня вышло **10 и 1**:

- **На шаге 5 — 10 запросов:** 1 запрос за всеми выдачами, плюс 7 запросов за разными книгами, плюс 2 за читателями. Почему за читателями 2, а не 3 (у выдач три разных читателя)? Анну Hibernate уже загрузил на шаге 2 и помнит её — это кэш первого уровня из теории, раздел 7.
- **На шаге 6 — 1 запрос** с двумя `join`: и выдачи, и книги, и читатели пришли разом.

Результат на экране одинаковый, а нагрузка на базу отличается в десять раз. На реальных объёмах — в сотни.

Открой DBeaver и посмотри таблицу `flyway_schema_history`: там две строки, по одной на каждую применённую миграцию, с датой, временем выполнения и контрольной суммой.

**Сверка рабочего дерева после шага 8** · ветка `lesson-04-jpa`

```text
polka/
└── src/main/java/dev/polka/
    ├── domain/
    │   ├── Book.java                                    шаг 5
    │   ├── User.java                                    шаг 5
    │   ├── Loan.java                                    шаг 5
    │   └── Role.java                                    шаг 5
    ├── repository/
    │   ├── BookRepository.java                          шаг 6
    │   ├── LoanRepository.java                          шаг 6
    │   ├── UserRepository.java                          шаг 6
    │   └── BookAvailability.java                        шаг 6
    └── playground/
        ├── JdbcPlayground.java                          шаг 7
        └── JpaPlayground.java                           шаг 8
```

Рядом с этими пакетами пока есть `hello/` из урока 03. После каждого эксперимента шага 9 восстанови рабочий вариант файла.

### Шаг 9. Три эксперимента, которые спрашивают на собеседовании

![Ленивая связь — закрытая сессия. Ошибка validate — поле расходится со схемой. Ошибка Flyway — изменён старый файл.](../illustrations/04-jpa-hibernate/shag-9-tri-eksperimenta-kotorye-sprashivayut-na-sobesedovanii.svg)

После каждого эксперимента возвращай код как было.

**А. `LazyInitializationException`.** Убери `@Transactional(readOnly = true)` над методом `run` в `JpaPlayground` и запусти. Приложение упадёт:

```
org.hibernate.LazyInitializationException: Could not initialize proxy [dev.polka.domain.User#2] - no session
```

Без общей транзакции каждый вызов репозитория выполняется в своей маленькой транзакции. `findAll()` вернул выдачи, транзакция закрылась, и когда мы открываем «коробку» `loan.getUser()`, загрузить её уже нечем.

**Б. Сущность не совпадает с таблицей.** Переименуй в `Book` поле `title` в `name` (и в конструкторе с геттером тоже) и запусти:

```
Schema validation: missing column [name] in table [books]
```

Это сработал `ddl-auto: validate`: Hibernate при старте сверил сущности с таблицами и не нашёл колонку `name`. Несоответствие видно сразу при запуске, а не у пользователя в браузере.

**В. Изменить применённую миграцию.** Допиши в конец `V1__init.sql` любой комментарий (`-- test`) и запусти:

```
Validate failed: Migrations have failed validation
Migration checksum mismatch for migration version 1
```

Flyway пересчитал отпечаток файла, увидел, что тот изменился после применения, и остановил запуск. Правильный путь — новая миграция `V3__...`. Верни файл как был, и приложение снова запустится.

---

## Проверь себя

![Flyway — две миграции. Hibernate — схема совпала. JOIN FETCH — один SELECT.](../illustrations/04-jpa-hibernate/prover-sebya.svg)

- [ ] При старте Flyway применяет 2 миграции, Hibernate не ругается на схему.
- [ ] В логе видно, что склейка строк нашла 5 пользователей, а `PreparedStatement` — 0.
- [ ] Ты посчитала запросы при N+1 (10) и с `join fetch` (1) и можешь объяснить разницу.
- [ ] Ты видела `LazyInitializationException`, `Schema validation` и `checksum mismatch` и понимаешь, откуда каждая ошибка.

## Сверься с готовым кодом

![Симптом — найти шаг урока → Папка code — открыть файл из этого шага → Сравнение — проверить разницу в поведении.](../illustrations/shared/sver-sya-s-gotovym-kodom.svg)

[code/](code/) — полностью рабочий проект урока. Сравнить со своим в IDEA: выдели свою папку `src` и `04-jpa-hibernate/code/src` → **Compare Directories** (`Ctrl+D`).

## Частые ошибки

![Connection refused — проверь базу. Missing column — сверь @Column и SQL. Checksum mismatch — сверь миграцию.](../illustrations/04-jpa-hibernate/chastye-oshibki.svg)

| Симптом | Причина | Что делать |
|---|---|---|
| `Connection to localhost:5432 refused` | База не запущена | `docker compose up -d` |
| `Found non-empty schema(s) "public" but no schema history table` | В базе остались таблицы из урока 02 | Шаг 2: `docker compose down -v`, затем `docker compose up -d` |
| `Schema validation: missing column [...]` | Поле сущности не совпадает с колонкой таблицы | Сверь имена: `publishedYear` ↔ `published_year` |
| `Migration checksum mismatch` | Изменён уже применённый файл миграции | Верни файл как был или (только у себя локально!) пересоздай базу через `down -v` |
| `No property 'userId' found for type 'Loan'` | Опечатка в имени метода репозитория | Имя метода должно совпадать с полями сущности: `countByUserIdAnd...` |
| `For queries with named parameters you need to provide names for method parameters` | Нет `@Param("...")` у параметра `@Query` | Добавь `@Param` |
| IDEA не находит `@Entity` | Не загрузились зависимости после правки pom | **Maven → Reload project** |

## Сохрани работу

![Ветка урока — сохранить коммиты → Pull request — проверить и слить → Локальная main — забрать изменения.](../illustrations/shared/sokhrani-rabotu.svg)

```bash
git add .  # подготовить изменения в корне проекта и его подпапках
# Сохранить подготовленные правки в локальной истории с сообщением после -m.
git commit -m "Подключила PostgreSQL: миграции Flyway, сущности JPA, репозитории; разобрала N+1 и SQL-инъекции"
git push -u origin lesson-04-jpa  # отправить ветку на GitHub и связать её с удалённой веткой
```

Открой pull request и слей его в `main`. Запиши в `NOTES.md` по три строки про JDBC, Hibernate, Spring Data JPA и Flyway.

## Как рассказать на собеседовании

![Симптом — много SELECT в логе → Причина — догрузка связей → Исправление — запрос с JOIN FETCH.](../illustrations/04-jpa-hibernate/kak-rasskazat-na-sobesedovanii.svg)

> «Для работы с базой использую Spring Data JPA с Hibernate. Схемой управляет Flyway: версионированные SQL-миграции лежат в Git вместе с кодом, а Hibernate только сверяет сущности с таблицами (`ddl-auto: validate`). Все связи ленивые. На своём проекте я поймала проблему N+1: на восьми выдачах уходило десять запросов. Исправила через `join fetch` — стал один. Сложный отчёт по свободным экземплярам написала нативным SQL в `@Query`. Ещё разобралась, как работает чистый JDBC и что такое SQL-инъекция. Поэтому параметры в запросы передаю только через `PreparedStatement` или именованные параметры.»

**В резюме:** JDBC, JPA/Hibernate, Spring Data JPA (derived queries, JPQL, native queries, projections), Flyway.

---

## Топ-10 вопросов с собеседований

![JDBC — выполняет SQL. ORM — связывает классы с БД. Flyway — ведёт историю схемы.](../illustrations/04-jpa-hibernate/top-10-voprosov-s-sobesedovaniy.svg)

<details><summary>1. Что такое JDBC и из каких шагов состоит работа с ним?</summary>

![Connection — соединение с БД → PreparedStatement — запрос с параметрами → ResultSet — строки результата.](../illustrations/04-jpa-hibernate/1-jdbc-kak-java-razgovarivaet-s-bazoy.svg)

Стандартный API Java для работы с реляционными базами через драйвер конкретной СУБД. Шаги: получить `Connection` (обычно из пула через `DataSource`), создать `PreparedStatement`, подставить параметры, выполнить (`executeQuery` / `executeUpdate`), пройти по `ResultSet`, закрыть ресурсы (try-with-resources).
</details>

<details><summary>2. Чем Statement отличается от PreparedStatement? Что такое SQL-инъекция?</summary>

![SQL с параметром — структура запроса задана → Привязка значения — данные переданы отдельно → База — сравнивает значение.](../illustrations/04-jpa-hibernate/3-sql-in-ektsiya-i-pochemu-nuzhen-preparedstatement.svg)

SQL-инъекция — когда данные пользователя, склеенные со строкой запроса, становятся частью SQL: `' OR '1'='1` возвращает всех пользователей. `PreparedStatement` передаёт параметры отдельно от текста запроса, поэтому они всегда остаются значениями. Плюс база может переиспользовать план запроса.
</details>

<details><summary>3. Чем отличаются JPA, Hibernate и Spring Data JPA?</summary>

![JPA — контракт ORM. Hibernate — реализует контракт. Spring Data JPA — создаёт репозитории.](../illustrations/04-jpa-hibernate/4-orm-jpa-hibernate-spring-data-jpa.svg)

JPA — спецификация: интерфейсы и аннотации (`@Entity`, `EntityManager`). Hibernate — самая популярная реализация JPA, которая генерирует SQL. Spring Data JPA — надстройка над JPA: репозитории-интерфейсы, реализацию которых Spring создаёт сам, методы по имени, `@Query`, постраничный вывод.
</details>

<details><summary>4. Что такое сущность и какие к ней требования?</summary>

![Book — класс с @Entity. books — таблица в БД. @Id — поле первичного ключа.](../illustrations/04-jpa-hibernate/5-sushchnost-java-klass-kotoryy-svyazan-s-tablitsey.svg)

Класс, связанный с таблицей (`@Entity`), у которого есть поле-идентификатор (`@Id`). Нужен конструктор без параметров (может быть `protected`), класс и его методы не должны быть `final`: Hibernate создаёт наследников-прокси для ленивой загрузки.
</details>

<details><summary>5. Какие состояния бывают у сущности? Что такое dirty checking?</summary>

![Новый объект — transient → В контексте — managed → Вне контекста — detached.](../illustrations/04-jpa-hibernate/otvet-5-kakie-sostoyaniya-byvayut-u-sushchnosti-chto-takoe-dirty-checking.svg)

Transient (новая, база о ней не знает), managed (в persistence context, изменения отслеживаются), detached (контекст закрыт), removed (помечена на удаление). Dirty checking — Hibernate при коммите сам находит изменённые managed-сущности и делает `UPDATE`, вызывать `save()` не нужно.
</details>

<details><summary>6. Чем LAZY отличается от EAGER? Что такое LazyInitializationException?</summary>

![Loan — загружена выдача → Ссылка на Book — ленивый объект → Чтение названия — догрузка при необходимости.](../illustrations/04-jpa-hibernate/6-svyazi-mezhdu-sushchnostyami-i-lenivaya-zagruzka.svg)

EAGER загружает связь сразу вместе с сущностью, LAZY — при первом обращении, через прокси. По умолчанию `@ManyToOne` и `@OneToOne` — EAGER, `@OneToMany` и `@ManyToMany` — LAZY. `LazyInitializationException` — обращение к ленивой связи после закрытия сессии (транзакции). Лечится загрузкой нужного внутри транзакции (`join fetch`, `@EntityGraph`).
</details>

<details><summary>7. Что такое проблема N+1 и как её решить?</summary>

![В песочнице урока обход выдач с ленивыми связями выполняет 10 запросов. JOIN FETCH загружает те же данные одним запросом.](../illustrations/04-jpa-hibernate/8-problema-n-1.svg)

Один запрос загружает N сущностей, а потом при обращении к ленивой связи каждой уходит ещё по запросу: итого N+1. Решения: `join fetch` в JPQL, `@EntityGraph`, выборка сразу в DTO или проекцию, пакетная загрузка (`default_batch_fetch_size`).
</details>

<details><summary>8. Как писать запросы в Spring Data JPA?</summary>

![Имя метода — производный запрос. @Query — JPQL. nativeQuery — SQL конкретной базы.](../illustrations/04-jpa-hibernate/otvet-8-kak-pisat-zaprosy-v-spring-data-jpa.svg)

Методы по имени (`findByEmail`, `countByUserIdAndReturnedAtIsNull`), `@Query` на JPQL (по сущностям и их полям), `@Query(nativeQuery = true)` на обычном SQL, спецификации и Criteria API для динамических фильтров. Результат можно получить в сущность, проекцию-интерфейс или DTO.
</details>

<details><summary>9. Зачем нужны миграции? Flyway или Liquibase? Какие бывают значения ddl-auto?</summary>

![V1 — создание схемы → V2 — начальные записи → История Flyway — версии и контрольные суммы.](../illustrations/04-jpa-hibernate/12-migratsii-i-flyway.svg)

Миграции — версионированные изменения схемы в Git, одинаково применяются на всех окружениях. Flyway — обычные SQL-файлы `V1__...sql`, история в `flyway_schema_history`, применённые файлы менять нельзя. Liquibase — changelog в XML/YAML/SQL и откат изменений. `ddl-auto`: `create`, `create-drop`, `update`, `validate`, `none`; вместе с миграциями ставят `validate`.
</details>

<details><summary>10. Зачем нужен пул соединений?</summary>

![Приложение — просит соединение → Пул — выдаёт свободное → close() — возврат в пул.](../illustrations/04-jpa-hibernate/2-pul-soedineniy.svg)

Открывать соединение с базой долго, поэтому приложение держит несколько открытых соединений и переиспользует их. В Spring Boot по умолчанию HikariCP. Размер пула ограничивает, сколько запросов к базе может выполняться одновременно.
</details>

---

Дальше: [Урок 05. Сервисы и REST API](../05-rest-api/LESSON.md)
