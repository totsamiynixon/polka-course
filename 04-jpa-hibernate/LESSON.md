# Урок 04. JDBC, JPA, Hibernate и Flyway

> **Зачем для собеседования:** «Spring/Hibernate, SQL, JDBC» стоят в требованиях почти каждой вакансии. Проблема N+1, LAZY и EAGER, жизненный цикл сущности, SQL-инъекции, миграции — одни из самых частых вопросов у джунов.
> **Время:** 3–4 часа.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

- Подключим приложение к PostgreSQL.
- Настроим Flyway: он сам создаст таблицы и заполнит их данными из урока 02.
- Сначала поработаем с базой на «чистом» JDBC и своими глазами увидим SQL-инъекцию.
- Затем опишем таблицы Java-классами (сущностями) и будем работать через Hibernate и Spring Data JPA.
- Поймаем и исправим проблему N+1, получим `LazyInitializationException` и ещё пару ошибок, которые любят спрашивать.

---

## Часть 1. Теория

> Минут 40 чтения. Это самая «вопросная» тема курса — прочитай внимательно.

### 1. JDBC — как Java говорит с базой

**JDBC** (Java Database Connectivity) — стандартный API Java для работы с реляционными базами. Для каждой СУБД есть свой **драйвер** (у нас `org.postgresql:postgresql`), а код одинаковый:

```java
try (Connection connection = dataSource.getConnection();              // 1. соединение
     PreparedStatement statement = connection.prepareStatement(
             "SELECT id, title FROM books WHERE author LIKE ?")) {    // 2. запрос с параметром
    statement.setString(1, "Мартин%");                                 // 3. подставили значение
    try (ResultSet rows = statement.executeQuery()) {                  // 4. выполнили
        while (rows.next()) {                                          // 5. идём по строкам
            System.out.println(rows.getLong("id") + " " + rows.getString("title"));
        }
    }
}   // try-with-resources закроет всё само, даже при исключении
```

Много кода на один запрос, и всё руками: открыть, подставить, перебрать строки, превратить их в объекты, закрыть. Всё, о чём дальше, — это надстройки над JDBC, которые делают эту работу за нас.

**Пул соединений.** Открыть соединение с базой долго (десятки миллисекунд). Поэтому приложение держит несколько открытых соединений и раздаёт их по очереди: взял — выполнил запрос — вернул в пул. В Spring Boot пул — это **HikariCP**, он создаётся сам. Строчка `HikariPool-1 - Start completed.` в логе — это он. `DataSource` — «источник соединений», за которым прячется пул.

### 2. SQL-инъекция и PreparedStatement

Если собирать SQL склейкой строк, злоумышленник может вписать в поле формы кусок SQL:

```java
String email = "' OR '1'='1";   // «email», введённый в форму
String sql = "SELECT email FROM users WHERE email = '" + email + "'";
// получилось: SELECT email FROM users WHERE email = '' OR '1'='1'  → вернёт ВСЕХ пользователей
```

`PreparedStatement` с параметрами `?` передаёт значение отдельно от текста запроса, поэтому оно всегда остаётся просто текстом и не может стать частью SQL. В уроке ты запустишь оба варианта: склейка найдёт 5 пользователей, `PreparedStatement` — 0.

**Правило:** никогда не склеивай SQL с данными от пользователя. Параметры — через `?` в JDBC, `:name` в JPQL и JdbcClient.

### 3. ORM, JPA, Hibernate, Spring Data JPA

**ORM** (Object-Relational Mapping) — технология, которая связывает объекты Java со строками таблиц. Мы работаем с объектами (`book.getTitle()`, `loans.save(loan)`), а SQL пишется за нас.

Три слова, которые путают все новички, а на собеседовании спрашивают почти всегда:

| | Что это | Аналогия |
|---|---|---|
| **JPA** (Jakarta Persistence API) | **Спецификация**: набор интерфейсов и аннотаций (`@Entity`, `@Id`, `EntityManager`) | Стандарт розетки |
| **Hibernate** | **Реализация** JPA — библиотека, которая реально генерирует SQL | Конкретный прибор, который включается в розетку |
| **Spring Data JPA** | **Надстройка** Spring над JPA: пишешь интерфейс репозитория — реализацию Spring создаёт сам | Умный удлинитель с кнопками |

### 4. Сущность

**Сущность** (entity) — Java-класс, связанный с таблицей: один объект — одна строка.

```java
@Entity                                                  // это сущность
@Table(name = "loans")                                   // её таблица
public class Loan {

    @Id                                                  // первичный ключ
    @GeneratedValue(strategy = GenerationType.IDENTITY)  // значение выдаёт база (BIGSERIAL)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false) // много выдач → один читатель
    @JoinColumn(name = "user_id")                        // колонка внешнего ключа
    private User user;

    private LocalDateTime borrowedAt;                    // колонка borrowed_at

    protected Loan() {}                                  // пустой конструктор нужен Hibernate
}
```

- Spring сам переводит имена полей в имена колонок: `borrowedAt` → `borrowed_at`.
- Hibernate создаёт объект через **конструктор без параметров** и заполняет поля из строки базы. Поэтому он обязателен (можно `protected`), а класс не может быть `final`.
- `@Enumerated(EnumType.STRING)` хранит enum текстом (`'ADMIN'`). По умолчанию хранился бы номер (`1`), и перестановка значений в enum испортила бы все данные.

### 5. Связи и загрузка: LAZY и EAGER

| Аннотация | Пример | Загрузка по умолчанию |
|---|---|---|
| `@ManyToOne` | много выдач → один читатель | **EAGER** |
| `@OneToMany` | один читатель → много выдач | LAZY |
| `@ManyToMany` | книги ↔ жанры (через таблицу-связку) | LAZY |
| `@OneToOne` | пользователь → профиль | **EAGER** |

- **EAGER** (жадно) — связанный объект загружается сразу вместе с основным.
- **LAZY** (лениво) — вместо объекта подставляется «заглушка» (прокси), а настоящий запрос уходит в базу при первом обращении к ней.

Хорошая практика — **везде LAZY** и явная загрузка там, где связь действительно нужна (`join fetch`). EAGER незаметно подтягивает лишние данные во все запросы.

### 6. Persistence context: Hibernate следит за объектами

Внутри транзакции у Hibernate есть **persistence context** («контекст постоянства») — набор объектов, которые он загрузил и за которыми следит. У сущности четыре состояния:

- **transient** — создана через `new`, база о ней не знает;
- **managed** — загружена или сохранена в текущей транзакции, Hibernate следит за ней;
- **detached** — транзакция закончилась, объект есть, но слежки больше нет;
- **removed** — помечена на удаление.

Два важных следствия:

1. **Dirty checking.** Меняешь поле managed-сущности — и при коммите Hibernate **сам** сделает `UPDATE`. Вызывать `save()` не нужно. В уроке 05 мы этим воспользуемся: `loan.markReturned(now)`, и всё.
2. **Кэш первого уровня.** Внутри одной транзакции Hibernate не загружает один и тот же объект дважды. В уроке ты увидишь это вживую: Анна, загруженная на шаге 2 песочницы, на шаге 5 уже не запрашивается повторно.

### 7. Проблема N+1

Самый частый вопрос про Hibernate. Загружаем список выдач и у каждой спрашиваем читателя и книгу:

```java
List<Loan> all = loans.findAll();            // 1 запрос за выдачами
for (Loan loan : all) {
    loan.getUser().getName();                // + запрос за каждым читателем
    loan.getBook().getTitle();               // + запрос за каждой книгой
}
```

Связи ленивые, поэтому на каждую выдачу уходят дополнительные запросы: **1 + N**. В «Полке» на 8 выдачах вышло **10 запросов**. На тысяче строк было бы две тысячи, и страница открывалась бы секундами.

Как лечить:

- **`join fetch`** в JPQL — загрузить связи тем же запросом: `select l from Loan l join fetch l.book join fetch l.user` — **1 запрос**;
- **`@EntityGraph`** на методе репозитория — то же самое аннотацией;
- **выборка сразу в DTO** или проекцию — только нужные колонки;
- `hibernate.default_batch_fetch_size` — подгружать связи пачками (не 1 + N, а 1 + N/размер).

### 8. LazyInitializationException и open-in-view

Если обратиться к ленивой связи, когда транзакция уже закрыта, загрузить её нечем:

```
org.hibernate.LazyInitializationException: Could not initialize proxy [dev.polka.domain.User#2] - no session
```

Решение — загружать всё нужное **внутри** транзакции (в сервисе), например через `join fetch`.

У Spring Boot есть настройка `spring.jpa.open-in-view` (по умолчанию `true`): она держит соединение с базой открытым до конца обработки HTTP-запроса, и ленивые связи «магически» загружаются даже в контроллере. Звучит удобно, но так прячутся N+1 и соединения держатся дольше нужного. Поэтому мы её выключаем: `open-in-view: false`.

### 9. Три способа писать запросы в Spring Data JPA

```java
public interface LoanRepository extends JpaRepository<Loan, Long> {

    // 1. Метод по имени — Spring сам построит SQL из названия
    long countByUserIdAndReturnedAtIsNull(Long userId);

    // 2. JPQL — язык запросов по сущностям и их полям (не по таблицам!)
    @Query("select l from Loan l join fetch l.book where l.user.id = :userId and l.returnedAt is null")
    List<Loan> findActiveByUser(@Param("userId") Long userId);
}

public interface BookRepository extends JpaRepository<Book, Long> {

    // 3. Нативный SQL — когда запрос сложный или нужны возможности конкретной СУБД
    @Query(value = "SELECT ... FROM books b LEFT JOIN loans l ...", nativeQuery = true)
    Page<BookAvailability> search(@Param("query") String query, Pageable pageable);
}
```

`JpaRepository` бесплатно даёт `findById`, `findAll`, `save`, `delete`, `count`, постраничный вывод и сортировку.

**Проекция** (`BookAvailability`) — интерфейс с геттерами, в который Spring раскладывает колонки результата. Подходит, когда нужна не сущность, а конкретный набор данных — например, книга плюс вычисленное число свободных экземпляров.

### 10. Когда что использовать

| Инструмент | Когда |
|---|---|
| **Spring Data JPA** | Обычная работа с сущностями: найти, сохранить, изменить |
| **JPQL / нативный SQL в `@Query`** | Сложные выборки, отчёты, оптимизация запросов |
| **JdbcClient / JdbcTemplate** (урок 05) | Отчёты и массовые операции, где сущности не нужны; максимальный контроль над SQL |
| **Чистый JDBC** | Почти никогда вручную — но надо понимать, что всё остальное работает поверх него |

### 11. Миграции и Flyway

Схема базы меняется вместе с кодом: сегодня добавили колонку, завтра таблицу. Если менять её руками, у всех окажутся разные базы. **Миграции** — SQL-скрипты с версиями, которые лежат в Git рядом с кодом и применяются автоматически:

```
src/main/resources/db/migration/
├── V1__init.sql            ← схема
├── V2__seed.sql            ← тестовые данные
└── V3__set_passwords.sql   ← урок 07
```

При старте приложения **Flyway** смотрит в служебную таблицу `flyway_schema_history`, какие версии уже применены, и выполняет только новые. У каждого файла он запоминает контрольную сумму. Поэтому **уже применённую миграцию менять нельзя**: Flyway заметит подмену и остановит приложение. Нужны изменения — пишешь новую миграцию `V4__...`.

**`ddl-auto`** — настройка, может ли Hibernate сам менять схему: `create` / `create-drop` (пересоздать таблицы), `update` (попытаться дописать), `validate` (только сверить), `none`. С Flyway ставим **`validate`**: схемой управляют миграции, а Hibernate при старте проверяет, что сущности совпадают с таблицами. `update` на проде опасен: колонки он не удаляет, данные не переносит и может сделать что-нибудь неожиданное.

### 12. Flyway или Liquibase

Liquibase встречается в вакансиях так же часто, как Flyway. Задача у них одна, а подход разный:

| | Flyway | Liquibase |
|---|---|---|
| Формат | Обычные SQL-файлы `V1__...sql` | «Changelog» на XML, YAML или SQL |
| Порог входа | Ниже: пишешь просто SQL | Выше: свой формат описания изменений |
| Откат изменений | В бесплатной версии — только новой миграцией | Есть команды отката (rollback) |
| Разные СУБД | SQL пишется под конкретную базу | Один changelog → SQL под разные базы |

Та же таблица в Liquibase (YAML) выглядела бы так:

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

На собеседовании достаточно сказать: «в проекте использовала Flyway; с Liquibase не работала, но знаю, что это то же самое — версионированные миграции, только в формате changelog и с поддержкой отката».

---

## Часть 2. Практика

### Шаг 0. Ветка под урок

```bash
git switch main && git pull
git switch -c lesson-04-jpa
```

### Шаг 1. Зависимости

Добавь в `pom.xml` внутрь `<dependencies>`. 📋 **Можно скопировать** ([готовый pom](code/pom.xml)):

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

Нажми в IDEA значок **Load Maven Changes** (или **Maven → Reload project**).

### Шаг 2. Чистая база для Flyway

В базе остались таблицы из урока 02, созданные руками. Если запустить Flyway поверх них, приложение упадёт:

```
Found non-empty schema(s) "public" but no schema history table.
Use baseline() or set baselineOnMigrate to true to initialize the schema history table.
```

Flyway видит таблицы, которые создавал не он, и отказывается их трогать. Начнём с чистой базы — с этого момента схемой управляет только Flyway:

```bash
docker compose down -v      # -v удаляет и данные
docker compose up -d
```

> Без Docker: в pgAdmin удали базу `polka` и создай заново (вторая команда из `00-create-database.sql`).

### Шаг 3. Настройки подключения

`src/main/resources/application.yml`. 📋 **Можно скопировать** ([готовый](code/src/main/resources/application.yml)), но прочитай комментарии: про `ddl-auto` и `open-in-view` спрашивают.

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

`jdbc:postgresql://localhost:5432/polka` — это JDBC URL: протокол `jdbc`, драйвер `postgresql`, хост, порт и имя базы.

### Шаг 4. Миграции

Создай папку `src/main/resources/db/migration` и два файла. 📋 **Можно скопировать**: схему ты уже набирала руками в уроке 02.

- `V1__init.sql` — схема из `sql/01-schema.sql` урока 02, **без строк `DROP TABLE`**: Flyway выполняет миграцию один раз, удалять нечего. [Готовый файл](code/src/main/resources/db/migration/V1__init.sql).
- `V2__seed.sql` — данные из `sql/02-seed.sql` без изменений. [Готовый файл](code/src/main/resources/db/migration/V2__seed.sql).

Имя файла важно: `V` + номер версии + **два** подчёркивания + описание + `.sql`.

### Шаг 5. Сущности

Создай пакет `dev.polka.domain` и четыре класса ([готовые файлы](code/src/main/java/dev/polka/domain)).

⌨️ **Набери руками.** Аннотации сущностей — основа всей работы с Hibernate. **Геттеры не набирай:** в IDEA поставь курсор внутрь класса → `Alt+Insert` → **Getter** → выбери все поля.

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

Аннотации импортируй из пакета **`jakarta.persistence`**: это стандарт JPA. Если IDEA предлагает несколько вариантов, выбирай его.

Сеттеров нет: поля меняются только через осмысленные методы (в следующем уроке появятся `book.update(...)` и `loan.markReturned(now)`). Так объект не может оказаться в странном состоянии. Это **инкапсуляция**, её спросят в вопросах про ООП.

### Шаг 6. Репозитории

Создай пакет `dev.polka.repository` ([готовые файлы](code/src/main/java/dev/polka/repository)).

⌨️ **Набери руками** `UserRepository` и `LoanRepository` — это три способа писать запросы, их спрашивают:

```java
// UserRepository.java — реализацию интерфейса Spring Data напишет сам
public interface UserRepository extends JpaRepository<User, Long> {

    // Метод по имени: Spring разберёт название и построит SELECT ... FROM users WHERE email = ?
    Optional<User> findByEmail(String email);
}
```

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
            countQuery = "...",  // отдельный запрос «сколько всего книг» — нужен для Page
            nativeQuery = true)  // запрос уходит в PostgreSQL как есть, на обычном SQL
    Page<BookAvailability> search(@Param("query") String query, Pageable pageable);
}
```

### Шаг 7. Песочница на чистом JDBC

Создай пакет `dev.polka.playground` и класс [`JdbcPlayground`](code/src/main/java/dev/polka/playground/JdbcPlayground.java). Это `CommandLineRunner`: Spring вызовет его метод `run` один раз сразу после старта.

⌨️ **Набери руками** первую часть: работу с `Connection`, `PreparedStatement` и `ResultSet`. Её спрашивают дословно («как выполнить запрос на чистом JDBC?»):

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

📋 **Вторую часть можно скопировать** из [готового файла](code/src/main/java/dev/polka/playground/JdbcPlayground.java): это демонстрация SQL-инъекции. Прочитай её и запусти.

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

### Шаг 8. Песочница на JPA и проблема N+1

Создай [`JpaPlayground`](code/src/main/java/dev/polka/playground/JpaPlayground.java). 📋 **Можно скопировать** — это временный код для экспериментов, в уроке 05 мы его удалим. Песочница делает то же самое через репозитории и специально устраивает N+1. Перезапусти приложение и посмотри в лог:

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

Теперь **посчитай SQL-запросы** (строки `org.hibernate.SQL`) между шагами 5 и 6, а потом после шага 6. У меня вышло **10 и 1**:

- на шаге 5: 1 запрос за выдачами + 7 запросов за разными книгами + 2 за читателями. Почему за читателями 2, а не 3? Анну Hibernate уже загрузил на шаге 2 и помнит её — это кэш первого уровня;
- на шаге 6: ровно один запрос с двумя `join`.

Открой DBeaver и посмотри на таблицу `flyway_schema_history`: там две строки, по одной на каждую применённую миграцию.

### Шаг 9. Три эксперимента, которые спрашивают на собеседовании

После каждого эксперимента возвращай код как было.

**А. `LazyInitializationException`.** Убери `@Transactional(readOnly = true)` над методом `run` в `JpaPlayground` и запусти:

```
org.hibernate.LazyInitializationException: Could not initialize proxy [dev.polka.domain.User#2] - no session
```

Без транзакции «сессия» Hibernate закрывается сразу после `findAll()`, и ленивую связь загрузить уже нечем.

**Б. Сущность не совпадает с таблицей.** Переименуй в `Book` поле `title` в `name` и запусти:

```
Schema validation: missing column [name] in table [books]
```

Это работает `ddl-auto: validate`: несоответствие видно сразу при старте, а не у пользователя в браузере.

**В. Изменить применённую миграцию.** Допиши в конец `V1__init.sql` любой комментарий (`-- test`) и запусти:

```
Validate failed: Migrations have failed validation
Migration checksum mismatch for migration version 1
```

Flyway защищает от «тихих» изменений истории. Правильный путь — новая миграция `V3__...`.

---

## Проверь себя

- [ ] При старте Flyway применяет 2 миграции, Hibernate не ругается на схему.
- [ ] В логе видно, что склейка строк нашла 5 пользователей, а `PreparedStatement` — 0.
- [ ] Ты посчитала запросы N+1 (10) и `join fetch` (1) и можешь объяснить разницу.
- [ ] Ты видела `LazyInitializationException`, `Schema validation` и `checksum mismatch`.

## Сверься с готовым кодом

[code/](code/) — полностью рабочий проект урока. Сравнить со своим в IDEA: выдели свою папку `src` и `04-jpa-hibernate/code/src` → **Compare Directories** (`Ctrl+D`).

## Частые ошибки

| Симптом | Причина | Что делать |
|---|---|---|
| `Connection to localhost:5432 refused` | База не запущена | `docker compose up -d` |
| `Found non-empty schema(s) "public" but no schema history table` | В базе остались таблицы из урока 02 | Шаг 2: `docker compose down -v`, `docker compose up -d` |
| `Schema validation: missing column [...]` | Поле сущности не совпадает с колонкой таблицы | Сверь имена: `publishedYear` ↔ `published_year` |
| `Migration checksum mismatch` | Изменён уже применённый файл миграции | Верни файл как был или (только локально!) пересоздай базу через `down -v` |
| `No property 'userId' found for type 'Loan'` | Опечатка в имени метода репозитория | Имя метода должно совпадать с полями сущности: `countByUserIdAnd...` |
| `For queries with named parameters you need to provide names for method parameters` | Нет `@Param("...")` у параметра `@Query` | Добавь `@Param` |

## Сохрани работу

```bash
git add .
git commit -m "Подключила PostgreSQL: миграции Flyway, сущности JPA, репозитории; разобрала N+1 и SQL-инъекции"
git push -u origin lesson-04-jpa
```

Открой pull request и слей его в `main`. Запиши в `NOTES.md` про JDBC, Hibernate, Spring Data JPA и Flyway.

## Как рассказать на собеседовании

> «Для работы с базой использую Spring Data JPA с Hibernate. Схемой управляет Flyway: версионированные SQL-миграции лежат в Git, а Hibernate только сверяет сущности с таблицами (`ddl-auto: validate`). Все связи ленивые. На своём проекте я поймала проблему N+1: на восьми выдачах вышло десять запросов. Исправила через `join fetch`, стал один. Сложный отчёт по свободным экземплярам написала нативным SQL в `@Query`. Ещё разобралась с чистым JDBC и SQL-инъекцией: поэтому параметры передаю только через `PreparedStatement` или именованные параметры.»

**В резюме:** JDBC, JPA/Hibernate, Spring Data JPA (derived queries, JPQL, native queries, projections), Flyway.

---

## Топ-10 вопросов с собеседований

<details><summary>1. Что такое JDBC и из каких шагов состоит работа с ним?</summary>

Стандартный API Java для работы с реляционными базами через драйвер конкретной СУБД. Шаги: получить `Connection` (обычно из пула через `DataSource`), создать `PreparedStatement`, подставить параметры, выполнить (`executeQuery` / `executeUpdate`), пройти по `ResultSet`, закрыть ресурсы (try-with-resources).
</details>

<details><summary>2. Чем Statement отличается от PreparedStatement? Что такое SQL-инъекция?</summary>

SQL-инъекция — когда данные пользователя, склеенные со строкой запроса, становятся частью SQL (`' OR '1'='1` возвращает всех пользователей). `PreparedStatement` передаёт параметры отдельно от текста запроса, поэтому они всегда остаются значениями. Плюс база может переиспользовать план запроса.
</details>

<details><summary>3. Чем отличаются JPA, Hibernate и Spring Data JPA?</summary>

JPA — спецификация: интерфейсы и аннотации (`@Entity`, `EntityManager`). Hibernate — самая популярная реализация JPA, которая генерирует SQL. Spring Data JPA — надстройка над JPA: репозитории-интерфейсы, реализацию которых Spring создаёт сам, методы по имени, `@Query`, постраничный вывод.
</details>

<details><summary>4. Что такое сущность и какие к ней требования?</summary>

Класс, связанный с таблицей (`@Entity`), у которого есть поле-идентификатор (`@Id`). Нужен конструктор без параметров (может быть `protected`), класс и его методы не должны быть `final`: Hibernate создаёт наследников-прокси для ленивой загрузки.
</details>

<details><summary>5. Какие состояния бывают у сущности? Что такое dirty checking?</summary>

Transient (новая, база о ней не знает), managed (в persistence context, изменения отслеживаются), detached (контекст закрыт), removed (помечена на удаление). Dirty checking — Hibernate при коммите сам находит изменённые managed-сущности и делает `UPDATE`, вызывать `save()` не нужно.
</details>

<details><summary>6. Чем LAZY отличается от EAGER? Что такое LazyInitializationException?</summary>

EAGER загружает связь сразу вместе с сущностью, LAZY — при первом обращении, через прокси. По умолчанию `@ManyToOne` и `@OneToOne` — EAGER, `@OneToMany` и `@ManyToMany` — LAZY. `LazyInitializationException` — обращение к ленивой связи после закрытия сессии (транзакции). Лечится загрузкой нужного внутри транзакции (`join fetch`, `@EntityGraph`).
</details>

<details><summary>7. Что такое проблема N+1 и как её решить?</summary>

Один запрос загружает N сущностей, а потом при обращении к ленивой связи каждой уходит ещё по запросу: итого N+1. Решения: `join fetch` в JPQL, `@EntityGraph`, выборка сразу в DTO или проекцию, пакетная загрузка (`default_batch_fetch_size`).
</details>

<details><summary>8. Как писать запросы в Spring Data JPA?</summary>

Методы по имени (`findByEmail`, `countByUserIdAndReturnedAtIsNull`), `@Query` на JPQL (по сущностям и полям), `@Query(nativeQuery = true)` на обычном SQL, спецификации и Criteria API для динамических фильтров. Результат можно получить в сущность, проекцию-интерфейс или DTO.
</details>

<details><summary>9. Зачем нужны миграции? Flyway или Liquibase? Какие бывают значения ddl-auto?</summary>

Миграции — версионированные изменения схемы в Git, одинаково применяются на всех окружениях. Flyway — обычные SQL-файлы `V1__...sql`, история в `flyway_schema_history`, применённые файлы менять нельзя. Liquibase — changelog в XML/YAML/SQL и откат изменений. `ddl-auto`: `create`, `create-drop`, `update`, `validate`, `none`; с миграциями ставят `validate`.
</details>

<details><summary>10. Зачем нужен пул соединений?</summary>

Открывать соединение с базой долго, поэтому приложение держит несколько открытых соединений и переиспользует их. В Spring Boot по умолчанию HikariCP. Размер пула ограничивает, сколько запросов к базе идёт одновременно.
</details>

---

Дальше: [Урок 05. Сервисы и REST API](../05-rest-api/LESSON.md)
