# Урок 06. Тесты

![Как поймать ошибку до релиза. Одно правило выдачи проверяется на нескольких уровнях.](../illustrations/06-tests/cover.svg)

> **Зачем для собеседования:** JUnit есть в требованиях вакансий, а вопросы «какие тесты вы писали?», «что такое мок?», «чем unit-тест отличается от интеграционного?» задают почти всегда. Проект с хорошими тестами сильно выделяет тебя среди других кандидатов.
> **Время:** 4–5 часов.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

![Сервис — проверить лимит. Контроллер — проверить статус. Весь проект — пройти сценарий выдачи.](../illustrations/06-tests/chto-sdelaem.svg)

- Напишем unit-тесты правил выдачи с Mockito — без Spring и без базы, они выполняются за миллисекунды.
- Проверим граничные значения лимита «не больше 3 книг» параметризованным тестом.
- Протестируем HTTP-слой: коды ответов, заголовки и JSON — через MockMvc.
- Проверим SQL-запросы на **настоящем** PostgreSQL, который Testcontainers сам поднимет в Docker.
- Напишем сквозной тест: приложение целиком, настоящие HTTP-запросы.
- Специально сломаем правило в коде и убедимся, что тест это поймал.

---

## Часть 1. Теория

![Условие — все экземпляры заняты → Действие — попытка взять книгу → Ожидание — сервис откажет.](../illustrations/06-tests/chast-1-teoriya.svg)

> Около 50 минут чтения.

### 1. Зачем вообще тесты

![Рабочее правило — зафиксировать тестом → Правка кода — запустить тест → Регрессия — получить сигнал об ошибке.](../illustrations/06-tests/1-zachem-voobshche-testy.svg)

Представь: через месяц ты правишь `LoanService`, чтобы добавить новое правило. Случайно меняешь `>=` на `>`. Всё компилируется, приложение запускается, в браузере вроде работает. А на деле теперь можно взять книгу, у которой все экземпляры уже на руках. Заметит это пользователь — через неделю, в самый неудобный момент.

**Автоматический тест** — это код, который вызывает твой код с заранее известными данными и проверяет, что результат именно такой, как нужно. Тесты запускаются одной командой за секунды, и их можно гонять после каждого изменения. Что они дают:

- **Ловят регрессии** — когда новое изменение ломает то, что раньше работало. Это главная польза.
- **Дают смелость менять код.** Отрефакторила, прогнала тесты, всё зелёное — ничего не сломала.
- **Служат документацией.** Тест `returnByAnotherReaderIsForbidden` лучше любого комментария объясняет, что чужую книгу вернуть нельзя.

### 2. Виды тестов и пирамида

![Основание пирамиды составляют многочисленные быстрые unit-тесты. Выше — интеграционные тесты взаимодействия компонентов. На вершине — несколько сквозных сценариев.](../illustrations/06-tests/2-vidy-testov-i-piramida.svg)

| Вид | Что проверяет | Скорость | Пример в «Полке» |
|---|---|---|---|
| **Unit** (модульный) | Один класс в изоляции. Всё, от чего он зависит, заменено «дублёрами» | Миллисекунды | `LoanServiceTest`: правила выдачи без базы |
| **Интеграционный** | Несколько частей вместе: код + база, код + HTTP | Секунды | `BookRepositoryTest`: SQL-запрос на настоящем PostgreSQL |
| **End-to-end** (сквозной) | Систему целиком, как её видит клиент | Секунды и больше | `LibraryFlowTest`: взять и вернуть книгу через HTTP |

**Пирамида тестов** — принцип соотношения тестов:

```
        /\         мало   — сквозные: медленные, хрупкие, но проверяют всё вместе
       /E2E\
      /------\
     /интегр. \    средне — проверяют стыки: SQL, HTTP, конфигурацию
    /----------\
   /   unit     \  много  — быстрые и точные: если упал, сразу понятно, где ошибка
  /--------------\
```

Почему так? Unit-тесты быстрые и точно указывают на сломанное место: упал `borrowRefusedAtLimit` — проблема в лимите. Сквозной тест проверяет всё сразу, но работает медленнее, а когда падает, приходится искать, где именно сломалось. Поэтому основную массу проверок делают unit-тестами, а интеграционными и сквозными проверяют стыки.

### 3. JUnit: как устроен тест

![Arrange — подготовить читателя → Act — вызвать метод → Assert — проверить результат.](../illustrations/06-tests/3-junit-kak-ustroen-test.svg)

**JUnit** — главная библиотека для тестов на Java (у нас версия 6, она же «JUnit Jupiter»). Тест — это обычный метод с аннотацией `@Test`:

```java
class LoanServiceTest {

    @BeforeEach                // выполнится перед КАЖДЫМ тестом
    void setUp() { ... }

    @Test
    @DisplayName("Выдача: книга выдаётся ровно на 14 дней")   // понятное название в отчёте
    void borrowCreatesLoanFor14Days() {
        // given — подготовка данных
        // when  — действие, которое проверяем
        // then  — проверка результата
    }
}
```

**Структура «given — when — then»** (её ещё называют Arrange — Act — Assert) делает тест читаемым:

- **given** (дано): подготовить данные и настроить дублёров;
- **when** (когда): выполнить одно действие — то, что проверяем;
- **then** (тогда): проверить результат.

Правила хорошего теста:

- **Один тест — одно поведение.** Тест `borrowRefusedWhenAllCopiesTaken` проверяет только это правило.
- **Название говорит, что проверяется.** Не `test1`, а `returnByAnotherReaderIsForbidden`. По имени упавшего теста должно быть понятно, что сломалось.
- **Тесты не зависят друг от друга** и проходят в любом порядке.

`@BeforeEach` выполняется перед каждым тестом, поэтому каждый тест начинает с чистого листа: свежий сервис, свежие моки.

### 4. AssertJ: проверки, которые читаются как текст

![assertThat — значение из результата → isEqualTo — ожидаемое значение → Отчёт JUnit — покажет расхождение.](../illustrations/06-tests/4-assertj-proverki-kotorye-chitayutsya-kak-tekst.svg)

Проверять результат удобно библиотекой **AssertJ**. Проверки читаются почти как предложение по-английски:

```java
assertThat(loan.getDueAt()).isEqualTo(LocalDateTime.of(2026, 10, 15, 10, 0));
assertThat(loan.isActive()).isTrue();
assertThat(titles).containsExactly("Тестирование на котиках");

// проверить, что код бросает нужное исключение с нужным сообщением
assertThatThrownBy(() -> service.borrow(2L, 1L))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Все экземпляры «Чистый код» сейчас на руках");
```

Если проверка не прошла, AssertJ пишет понятное сообщение: что ожидалось и что получилось на самом деле.

### 5. Моки и Mockito: дублёры зависимостей

![Мок репозитория — задать ответ → Настоящий сервис — выполнить правило → verify — проверить вызов.](../illustrations/06-tests/5-moki-i-mockito-dublery-zavisimostey.svg)

`LoanService` зависит от трёх репозиториев и часов. Если тестировать его с настоящими репозиториями, понадобится база, тест станет медленным, а данные в базе будут мешать. Нам же нужно проверить только **логику сервиса**: правильно ли он применяет правила.

Решение — подменить репозитории **дублёрами**, как в кино подменяют актёра каскадёром. Библиотека **Mockito** создаёт такие объекты-дублёры — **моки**. Мок выглядит как настоящий `LoanRepository`, но ничего не делает, пока ты не скажешь, что ему отвечать:

```java
@Mock LoanRepository loans;        // мок: объект-дублёр

// «когда спросят, сколько книг у пользователя 2, ответь 3»
when(loans.countByUserIdAndReturnedAtIsNull(2L)).thenReturn(3L);

// ... вызываем сервис ...

// «проверь, что метод save НИ РАЗУ не вызывали»
verify(loans, never()).save(any());
```

Главные возможности Mockito:

| Что | Как | Зачем |
|---|---|---|
| Создать мок | `@Mock LoanRepository loans;` | Дублёр зависимости |
| Научить отвечать | `when(мок.метод(...)).thenReturn(значение)` | Подготовить нужную ситуацию |
| Научить бросать исключение | `when(...).thenThrow(new ...)` | Проверить обработку ошибок |
| Проверить вызов | `verify(мок).метод(...)` | Убедиться, что сервис что-то сделал |
| Проверить, что вызова не было | `verify(мок, never()).метод(...)` | «Ничего не сохранили» |
| Проверить порядок вызовов | `InOrder order = inOrder(a, b); order.verify(a)...` | Сначала история, потом книга |
| Собрать объект с моками | `@InjectMocks BookService service;` | Mockito сам передаст моки в конструктор |

Если методу мока ничего не сказали, он вернёт «пустое» значение: `0`, `false`, `null`, пустой список. Это удобно: настраиваешь только то, что важно для конкретного теста.

**Mock, stub и spy — в чём разница?** Спрашивают часто:

- **Stub (заглушка)** — просто возвращает заготовленные ответы. `when(...).thenReturn(...)` — это stubbing.
- **Mock** — заглушка, которую ещё можно проверить: как её вызывали, сколько раз, с какими параметрами (`verify`). В Mockito любой `@Mock` умеет и то и другое.
- **Spy (шпион)** — обёртка над **настоящим** объектом: методы работают по-настоящему, но отдельные можно подменить, а вызовы — проверить.

**Строгость Mockito.** Если настроить ответ (`when(...)`), который тест ни разу не использовал, Mockito упадёт с `UnnecessaryStubbingException`. Это не придирка: лишняя настройка обычно значит, что тест проверяет не то, что ты думаешь.

### 6. Тест-дизайн: какие случаи проверять

![Если у читателя две книги, третью можно взять при наличии экземпляра. При трёх книгах на руках следующая выдача отклоняется.](../illustrations/06-tests/6-test-dizayn-kakie-sluchai-proveryat.svg)

Как понять, какие тесты написать для правила «не больше 3 книг на руках»? Проверять все числа от 0 до бесконечности бессмысленно. Тестировщики используют два приёма.

**Классы эквивалентности.** Все значения делятся на группы, внутри которых программа ведёт себя одинаково. Здесь их две: «0, 1 или 2 книги — можно взять ещё» и «3 и больше — нельзя». Достаточно проверить по представителю из каждой группы.

**Граничные значения.** Ошибки чаще всего живут на границах: вместо `>=` написали `>`, и сломалось ровно одно значение — 3. Поэтому обязательно проверяем значения вокруг границы: **2** (последнее «можно») и **3** (первое «нельзя»), а заодно 0 и 4.

```
книг на руках:   0    1    2  │  3    4
результат:       можно        │  нельзя
                         ▲    ▲
                  граничные значения
```

Чтобы не писать пять почти одинаковых тестов, в JUnit есть **параметризованный тест**: один метод выполняется с разными входными данными.

```java
@ParameterizedTest(name = "на руках {0} → можно взять ещё одну")
@ValueSource(longs = {0, 1, 2})
void borrowAllowedBelowLimit(long booksOnHands) { ... }
```

JUnit выполнит этот метод три раза: с 0, 1 и 2. В отчёте будет три отдельных теста.

**Что тестировать, а что нет:**

- ✅ бизнес-правила, граничные случаи, обработку ошибок (что будет, если книги нет, если выдача чужая);
- ❌ геттеры, сеттеры и сам фреймворк — Spring и Hibernate уже протестированы их авторами.

### 7. Как тестировать код со временем

![Clock.fixed — выбрать момент → LoanService — считает дату возврата → Проверка — ровно через 14 дней.](../illustrations/06-tests/7-kak-testirovat-kod-so-vremenem.svg)

Правило «срок возврата — 14 дней» зависит от текущего времени. Тест, который проверяет «срок = сейчас + 14 дней», будет неточным: между вычислением «сейчас» в тесте и в сервисе пройдут миллисекунды.

Помнишь, в уроке 05 мы сделали часы зависимостью (`Clock`)? Вот зачем. В тесте подставляем **«замороженные» часы**, у которых всегда одно и то же время:

```java
Clock fixedClock = Clock.fixed(Instant.parse("2026-10-01T10:00:00Z"), ZoneOffset.UTC);
service = new LoanService(loans, books, users, fixedClock);
```

Теперь «сейчас» в сервисе — всегда 1 октября 2026, 10:00, и можно проверить точную дату возврата: 15 октября, 10:00. Этот приём спрашивают как «как протестировать код, который зависит от текущего времени?».

### 8. Тесты со Spring: весь контекст или срез

![@WebMvcTest — контроллеры. @DataJpaTest — слой данных. @SpringBootTest — контекст приложения.](../illustrations/06-tests/8-testy-so-spring-ves-kontekst-ili-srez.svg)

Unit-тесты работают без Spring. Но как проверить, что контроллер отвечает на правильный адрес, возвращает 201 и правильный JSON? Или что SQL-запрос в репозитории правильный? Для этого в тесте нужен Spring.

**`@SpringBootTest`** поднимает **всё** приложение: все бины, подключение к базе, миграции. Это самый полный, но и самый медленный вариант.

**Тестовые срезы** поднимают только нужную часть приложения, поэтому они быстрее:

| Аннотация | Что поднимает | Для чего |
|---|---|---|
| `@WebMvcTest(Контроллер.class)` | Только веб-слой: контроллер, обработчики ошибок, JSON. Сервисов и базы нет | Коды ответов, заголовки, JSON, валидация |
| `@DataJpaTest` | Только JPA: сущности, репозитории, Flyway. Каждый тест — в транзакции, которая в конце откатывается | Запросы репозиториев |
| `@JdbcTest` | Только JDBC: DataSource, JdbcClient, Flyway | Код на чистом SQL (наш отчёт) |

В срезе `@WebMvcTest` нет сервисов. Чем их заменить? Моком, но уже внутри Spring: аннотация **`@MockitoBean`** кладёт мок в контекст вместо настоящего бина. (В старых туториалах для Spring Boot 3 это называлось `@MockBean` — в Spring Boot 4 его убрали.)

### 9. MockMvc: запросы без настоящего сервера

![MockMvc — собрать HTTP-запрос → Контроллер — вызов внутри процесса → andExpect — проверить статус и тело.](../illustrations/06-tests/9-mockmvc-zaprosy-bez-nastoyashchego-servera.svg)

В `@WebMvcTest` нет запущенного Tomcat. Запросы отправляет **MockMvc** — «браузер понарошку». Он передаёт запрос прямо в DispatcherServlet и возвращает ответ, как будто всё прошло по сети:

```java
mvc.perform(post("/api/loans")                      // отправить POST /api/loans
                .header("X-User-Id", 2)             // с заголовком
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"bookId": 6}"""))      // и телом
        .andExpect(status().isCreated())            // ожидаем 201
        .andExpect(header().string("Location", "/api/loans/100"))
        .andExpect(jsonPath("$.bookTitle").value("Рефакторинг"));   // поле bookTitle в JSON
```

**`jsonPath`** — язык адресов внутри JSON: `$` — корень, `$.bookTitle` — поле `bookTitle`, `$[0].id` — поле `id` первого элемента массива, `$.errors.bookId` — вложенное поле.

### 10. Testcontainers: настоящая база в тестах

![Тест — запускает контейнер → PostgreSQL — принимает настоящий SQL → Проверка — сверяет строки результата.](../illustrations/06-tests/10-testcontainers-nastoyashchaya-baza-v-testakh.svg)

Для тестов репозиториев нужна база. Раньше часто брали **H2** — маленькую базу, которая работает прямо в памяти Java. Проблема в том, что H2 — **другая** СУБД: у неё свои типы, функции и особенности SQL. Наш нативный запрос написан под PostgreSQL. Тест на H2 может пройти, а на настоящей базе запрос упадёт — или наоборот. Такой тест врёт.

**Testcontainers** решает это: прямо во время тестов запускает **настоящий PostgreSQL в Docker-контейнере**, а после тестов удаляет его. Каждый запуск тестов получает чистую базу той же версии, что и в работе.

В Spring Boot это настраивается одним классом:

```java
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection   // Spring Boot сам возьмёт у контейнера адрес, логин и пароль базы
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:17"));
    }
}
```

Тест подключает этот класс аннотацией `@Import(TestcontainersConfiguration.class)`. `@ServiceConnection` — удобная штука: не нужно никуда прописывать адрес базы, Spring Boot сам подключится к контейнеру. Flyway при старте накатит на свежую базу все миграции.

Цена: **для этих тестов нужен запущенный Docker.** Первый запуск займёт больше времени — Docker скачает образ `postgres:17`.

### 11. Покрытие кода

![Строка выполнена — попала в покрытие. Результат проверен — есть содержательный assert.](../illustrations/06-tests/11-pokrytie-koda.svg)

**Покрытие** (coverage) — какой процент строк кода выполнился во время тестов. В IDEA его показывает **Run with Coverage**: строки, которые тесты не затронули, подсвечиваются красным.

Покрытие полезно, чтобы **найти непроверенные места** («ага, ветку с `ForbiddenException` ни один тест не проходит»). Но **гнаться за 100% не нужно**: можно выполнить строку и ничего не проверить. Важнее, чтобы были проверены бизнес-правила и граничные случаи.

Честная проверка качества тестов — **сломать код и посмотреть, упадёт ли тест**. Этим мы и займёмся в конце урока.

---

## Часть 2. Практика

![Правила — написать unit-тесты → Слои — проверить HTTP и SQL → Сценарий — взять и вернуть книгу.](../illustrations/06-tests/chast-2-praktika.svg)

### Шаг 0. Ветка под урок

![main — перейти в основную ветку → git pull — забрать изменения → lesson-06-tests — создать ветку урока.](../illustrations/06-tests/shag-0-vetka-pod-urok.svg)

```bash
git switch main && git pull  # перейти на main и при успехе забрать изменения с GitHub
git switch -c lesson-06-tests  # создать от main ветку этого урока и перейти в неё
```

**Проверь, что Docker Desktop запущен** — он нужен тестам с Testcontainers.

> Если Docker у тебя не работает (запасной вариант из урока 00), unit-тесты и тесты контроллеров из шагов 3–5 всё равно пройдут. Тесты из шагов 6–7 и `PolkaApplicationTests` без Docker не запустятся — просто прочитай их.

### Шаг 1. Зависимости

![JUnit — запуск тестов. Mockito — дублёры. Testcontainers — база в Docker.](../illustrations/06-tests/shag-1-zavisimosti.svg)

📋 **Можно скопировать** в `pom.xml` ([готовый pom](code/pom.xml)):

```xml
<!-- В Spring Boot 4 у каждого стартера есть свой тестовый стартер:
     он подключает тестовые «срезы» (@DataJpaTest, @JdbcTest) для этой технологии -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa-test</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-flyway-test</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation-test</artifactId>
    <scope>test</scope>
</dependency>

<!-- Testcontainers: настоящий PostgreSQL в Docker прямо во время тестов -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-testcontainers</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers-junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers-postgresql</artifactId>
    <scope>test</scope>
</dependency>
```

`<scope>test</scope>` — эти библиотеки нужны только в тестах и в итоговый jar не попадут. JUnit, AssertJ, Mockito и MockMvc у нас уже есть: они пришли со стартером `spring-boot-starter-webmvc-test` ещё в уроке 03.

### Шаг 2. Настоящая база для тестов

![PostgreSQLContainer — временная база → Spring — получает подключение → Flyway — создаёт таблицы.](../illustrations/06-tests/shag-2-nastoyashchaya-baza-dlya-testov.svg)

📋 **Можно скопировать** — создай в `src/test/java/dev/polka` класс [`TestcontainersConfiguration`](code/src/test/java/dev/polka/TestcontainersConfiguration.java) (его код разобран в теории, раздел 10).

Затем обнови сгенерированный тест [`PolkaApplicationTests`](code/src/test/java/dev/polka/PolkaApplicationTests.java): добавь над классом `@Import(TestcontainersConfiguration.class)`.

```java
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PolkaApplicationTests {

    @Test
    void contextLoads() {
        // Тело пустое, и это нормально. Тест упадёт, если не создастся какой-нибудь бин,
        // не применятся миграции или сущности не совпадут со схемой БД.
    }
}
```

Раньше этот тест подключался к твоей базе из docker-compose. Теперь он получает свою, свежую базу в контейнере и не зависит от того, что лежит у тебя в `polka`.

Запусти его: зелёный треугольник рядом с классом. Первый запуск займёт около минуты — Docker скачивает образ. В логе увидишь строки Testcontainers:

```
Creating container for image: postgres:17
Container postgres:17 started
```

### Шаг 3. Unit-тесты правил выдачи

![Нет экземпляров — по данным мока все копии на руках → borrow — применяет правило → Исключение — проверка типа.](../illustrations/06-tests/shag-3-unit-testy-pravil-vydachi.svg)

Создай пакет `dev.polka.service` внутри `src/test/java` и класс `LoanServiceTest` ([готовый файл](code/src/test/java/dev/polka/service/LoanServiceTest.java)).

⌨️ **Набери руками** — это главный код урока. Начни с каркаса:

```java
@ExtendWith(MockitoExtension.class)   // включает Mockito: создаст моки для полей с @Mock
class LoanServiceTest {

    // «Замороженное» время: в тестах всегда 1 октября 2026, 10:00
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 1, 10, 0);

    @Mock
    LoanRepository loans;
    @Mock
    BookRepository books;
    @Mock
    UserRepository users;

    LoanService service;

    final User anna = user(2L, "Анна", Role.USER);
    final User boris = user(3L, "Борис", Role.USER);
    final User admin = user(1L, "Администратор", Role.ADMIN);
    final Book cleanCode = book(1L, "Чистый код", 2);

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new LoanService(loans, books, users, fixedClock);  // сервис собираем сами, без Spring
    }

    // ---------- вспомогательные методы: собираем тестовые объекты ----------

    static User user(Long id, String name, Role role) {
        User user = new User(name + "@polka.dev", name, "hash", role);
        // id обычно выдаёт база. В unit-тесте базы нет, поэтому ставим id прямо в поле
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    static Book book(Long id, String title, int copies) {
        Book book = new Book(title, "Автор", 2020, copies);
        ReflectionTestUtils.setField(book, "id", id);
        return book;
    }

    static Loan activeLoan(Long id, User user, Book book) {
        Loan loan = new Loan(user, book, NOW.minusDays(5), NOW.plusDays(9));
        ReflectionTestUtils.setField(loan, "id", id);
        return loan;
    }
}
```

Обрати внимание: сервис мы создаём сами, через `new LoanService(...)`, передавая моки и замороженные часы. Никакого Spring. Вот и пригодилось внедрение через конструктор из урока 03: с `@Autowired` на полях так бы не получилось.

`ReflectionTestUtils.setField(...)` — помощник Spring для тестов. У сущностей нет сеттера для `id`, а в тесте id нужен (сервис сравнивает, чья выдача). Поэтому записываем значение прямо в приватное поле.

Теперь тесты. ⌨️ **Первый — «книга выдаётся ровно на 14 дней»:**

```java
@Test
@DisplayName("Выдача: книга выдаётся ровно на 14 дней")
void borrowCreatesLoanFor14Days() {
    // given — подготовка: что «вернут» репозитории
    when(users.findById(2L)).thenReturn(Optional.of(anna));
    when(books.findById(1L)).thenReturn(Optional.of(cleanCode));
    when(loans.save(any(Loan.class))).thenAnswer(invocation -> invocation.getArgument(0));

    // when — действие, которое проверяем
    Loan loan = service.borrow(2L, 1L);

    // then — проверка результата
    assertThat(loan.getUser()).isEqualTo(anna);
    assertThat(loan.getBook()).isEqualTo(cleanCode);
    assertThat(loan.getBorrowedAt()).isEqualTo(NOW);
    assertThat(loan.getDueAt()).isEqualTo(LocalDateTime.of(2026, 10, 15, 10, 0));
}
```

Строчка `thenAnswer(invocation -> invocation.getArgument(0))` значит: «когда вызовут `save(loan)`, верни тот же объект, который передали». Так ведёт себя настоящий `save`. Остальные методы мока (`countBy…`, `existsBy…`) не настроены и вернут `0` и `false` — то есть «книг на руках нет, эта книга не выдана». Это ровно та ситуация, которая нам нужна.

⌨️ **Граничные значения лимита — параметризованные тесты:**

```java
// 0, 1, 2 книги на руках — можно взять ещё
@ParameterizedTest(name = "на руках {0} → можно взять ещё одну")
@ValueSource(longs = {0, 1, 2})
void borrowAllowedBelowLimit(long booksOnHands) {
    when(users.findById(2L)).thenReturn(Optional.of(anna));
    when(books.findById(1L)).thenReturn(Optional.of(cleanCode));
    when(loans.countByUserIdAndReturnedAtIsNull(2L)).thenReturn(booksOnHands);
    when(loans.save(any(Loan.class))).thenAnswer(invocation -> invocation.getArgument(0));

    assertThatCode(() -> service.borrow(2L, 1L)).doesNotThrowAnyException();
}

// 3 и больше — отказ
@ParameterizedTest(name = "на руках {0} → отказ")
@ValueSource(longs = {3, 4})
void borrowRefusedAtLimit(long booksOnHands) {
    when(users.findById(2L)).thenReturn(Optional.of(anna));
    when(books.findById(1L)).thenReturn(Optional.of(cleanCode));
    when(loans.countByUserIdAndReturnedAtIsNull(2L)).thenReturn(booksOnHands);

    assertThatThrownBy(() -> service.borrow(2L, 1L))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("3 книги");
    verify(loans, never()).save(any()); // главное: ничего не сохранили
}
```

Во втором тесте нет настройки `save`: при отказе сервис до него не доходит. Если бы мы её оставили, Mockito упал бы с `UnnecessaryStubbingException` — «ты настроила то, что не используется».

⌨️ **Остальные правила** — по тому же образцу ([готовый файл](code/src/test/java/dev/polka/service/LoanServiceTest.java)):

| Тест | Что настраиваем | Что проверяем |
|---|---|---|
| `borrowRefusedWhenAllCopiesTaken` | `countByBookIdAndReturnedAtIsNull(1L)` → `2L` (выдано 2 из 2) | Исключение с текстом «Все экземпляры «Чистый код» сейчас на руках», `save` не вызывался |
| `borrowRefusedWhenSameBookAlreadyOnHands` | `existsByUserIdAndBookIdAndReturnedAtIsNull(2L, 1L)` → `true` | «Эта книга уже у вас на руках» |
| `borrowUnknownBook` | `books.findById(999L)` → `Optional.empty()` | `NotFoundException` |
| `returnByOwner` | `findWithDetailsById(10L)` → выдача Анны; `users.findById(2L)` → Анна | `returnedAt` стал равен `NOW` |
| `returnByAnotherReaderIsForbidden` | выдача Анны, а возвращает Борис (id 3) | `ForbiddenException`, выдача всё ещё активна |
| `returnByAdmin` | выдача Анны, возвращает администратор (id 1) | Выдача закрыта |
| `returnTwiceIsRefused` | выдача уже с `markReturned(...)` | «Эта книга уже возвращена» |

Напиши их сама, сверяясь с таблицей, и только потом посмотри в готовый файл.

### Шаг 4. Unit-тесты каталога и @InjectMocks

![@Mock — репозитории → @InjectMocks — собирает BookService → Тест — вызывает настоящий метод.](../illustrations/06-tests/shag-4-unit-testy-kataloga-i-injectmocks.svg)

⌨️ **Набери руками `BookServiceTest`** ([готовый файл](code/src/test/java/dev/polka/service/BookServiceTest.java)). Здесь две новые вещи — `@InjectMocks` и проверка порядка вызовов:

```java
@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    BookRepository books;
    @Mock
    LoanRepository loans;

    // Mockito сам создаст BookService и передаст моки в его конструктор
    @InjectMocks
    BookService service;

    @Test
    @DisplayName("Удаление: сначала история выдач, потом сама книга")
    void deleteRemovesHistoryFirstThenBook() {
        Book book = new Book("Совершенный код", "Стив Макконнелл", 2004, 1);
        when(books.findById(2L)).thenReturn(Optional.of(book));
        // countByBookIdAndReturnedAtIsNull не настроен — мок по умолчанию вернёт 0

        service.delete(2L);

        // InOrder проверяет не только сами вызовы, но и их порядок
        InOrder order = inOrder(loans, books);
        order.verify(loans).deleteAllByBookId(2L); // иначе упадёт внешний ключ loans.book_id
        order.verify(books).delete(book);
    }
}
```

Ещё два теста в этом классе — «нельзя оставить экземпляров меньше, чем выдано» и «книгу, которая на руках, удалить нельзя» — напиши по аналогии.

### Шаг 5. Тест HTTP-слоя: @WebMvcTest

![POST /api/loans — запрос MockMvc → Мок сервиса — возвращает выдачу → 201 Created — проверить Location.](../illustrations/06-tests/shag-5-test-http-sloya-webmvctest.svg)

Создай `src/test/java/dev/polka/api/LoanApiControllerTest` ([готовый файл](code/src/test/java/dev/polka/api/LoanApiControllerTest.java)).

⌨️ **Набери руками:**

```java
@WebMvcTest(LoanApiController.class)   // поднять только веб-слой и только этот контроллер
@Import(ClockConfig.class)             // контроллеру нужны часы; @Configuration-классы срез сам не подключает
class LoanApiControllerTest {

    @Autowired
    MockMvc mvc;                       // «браузер понарошку»

    @MockitoBean
    LoanService loanService;           // в контексте вместо настоящего сервиса — мок

    @Test
    void borrowReturns201AndLocation() throws Exception {
        when(loanService.borrow(2L, 6L)).thenReturn(loan(100L, 2L, "Анна", 6L, "Рефакторинг"));

        mvc.perform(post("/api/loans")
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/loans/100"))
                .andExpect(jsonPath("$.bookTitle").value("Рефакторинг"))
                .andExpect(jsonPath("$.userName").value("Анна"))
                .andExpect(jsonPath("$.overdue").value(false));
    }

    @Test
    void borrowWhenRuleIsBrokenReturns409ProblemDetail() throws Exception {
        when(loanService.borrow(2L, 6L))
                .thenThrow(new BusinessRuleException("На руках уже 3 книги — сначала верните одну"));

        mvc.perform(post("/api/loans")
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("На руках уже 3 книги — сначала верните одну"));
    }

    @Test
    void borrowWithoutBookIdReturns400() throws Exception {
        mvc.perform(post("/api/loans")
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bookId").value("Укажите id книги"));

        verifyNoInteractions(loanService); // до сервиса запрос даже не дошёл
    }

    static Loan loan(Long loanId, Long userId, String userName, Long bookId, String title) {
        User user = new User(userName + "@polka.dev", userName, "hash", Role.USER);
        ReflectionTestUtils.setField(user, "id", userId); // id обычно выдаёт база, тут ставим сами
        Book book = new Book(title, "Автор", 2018, 1);
        ReflectionTestUtils.setField(book, "id", bookId);
        LocalDateTime now = LocalDateTime.now();
        Loan loan = new Loan(user, book, now, now.plusDays(14));
        ReflectionTestUtils.setField(loan, "id", loanId);
        return loan;
    }
}
```

Что проверяет этот тест, чего не проверяют unit-тесты сервиса: что адрес `/api/loans` и метод `POST` правильные; что ответ — 201 с заголовком `Location`; что `BusinessRuleException` превращается в 409 в формате `ProblemDetail` (это работа `ApiErrorHandler`); что валидация срабатывает до сервиса.

📋 Ещё два теста — «нет заголовка `X-User-Id` → 400» и «мои выдачи → JSON-массив» — можно скопировать из готового файла.

### Шаг 6. Тесты запросов на настоящем PostgreSQL

![Тестовые данные — PostgreSQL → Репозиторий — реальный запрос → AssertJ — проверить результат.](../illustrations/06-tests/shag-6-testy-zaprosov-na-nastoyashchem-postgresql.svg)

Создай `src/test/java/dev/polka/repository/BookRepositoryTest` ([готовый файл](code/src/test/java/dev/polka/repository/BookRepositoryTest.java)).

⌨️ **Набери руками первый тест** — он проверяет наш главный нативный запрос:

```java
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // не подменять БД на встроенную
@Import(TestcontainersConfiguration.class)
class BookRepositoryTest {

    @Autowired
    BookRepository books;
    @Autowired
    LoanRepository loans;
    @Autowired
    UserRepository users;

    User reader;
    Book book;

    @BeforeEach
    void setUp() {
        // В тестовой базе уже есть данные из миграции V2, поэтому создаём свои
        // с уникальными названиями — так чужие строки не влияют на результат
        reader = users.save(new User("reader@test.dev", "Тестовый читатель", "hash", Role.USER));
        book = books.save(new Book("Тестирование на котиках", "Иван Тестов", 2024, 3));
    }

    @Test
    void searchCountsOnlyActiveLoans() {
        LocalDateTime now = LocalDateTime.now();
        loans.save(new Loan(reader, book, now.minusDays(1), now.plusDays(13)));   // на руках
        Loan returned = new Loan(reader, book, now.minusDays(30), now.minusDays(16));
        returned.markReturned(now.minusDays(20));                                 // уже вернули
        loans.save(returned);

        Page<BookAvailability> page = books.search("котиках", PageRequest.of(0, 10));

        assertThat(page.getContent()).singleElement().satisfies(found -> {
            assertThat(found.getTitle()).isEqualTo("Тестирование на котиках");
            assertThat(found.getTotalCopies()).isEqualTo(3);
            assertThat(found.getAvailable()).isEqualTo(2); // 3 экземпляра − 1 на руках
        });
    }
}
```

Разберём незнакомое:

- `@AutoConfigureTestDatabase(replace = NONE)` — по умолчанию `@DataJpaTest` пытается подменить базу на встроенную (H2). Эта строка говорит: «не подменяй, используй ту, что дал Testcontainers».
- Этот тест проверяет ровно ту ловушку из урока 02: выдача, которую уже вернули, не должна уменьшать число свободных экземпляров.
- Каждый тест `@DataJpaTest` выполняется в транзакции, которая **в конце откатывается**. Данные, созданные в `setUp`, после теста исчезают, и тесты не мешают друг другу.

📋 Два оставшихся теста — «поиск без учёта регистра и по автору» и «просроченные выдачи» — а также [`ReportRepositoryTest`](code/src/test/java/dev/polka/repository/ReportRepositoryTest.java) на `@JdbcTest` можно скопировать. Обязательно прочитай их.

### Шаг 7. Сквозной тест

![Глеб берёт книгу — свободно ноль → Мои выдачи — книга в списке → Возврат — повтор даёт 409.](../illustrations/06-tests/shag-7-skvoznoy-test.svg)

📋 **Можно скопировать** [`LibraryFlowTest`](code/src/test/java/dev/polka/LibraryFlowTest.java), но прочитай его внимательно — о таком тесте спрашивают «а у вас есть интеграционные тесты?».

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LibraryFlowTest {

    @LocalServerPort
    int port; // порт, который достался приложению

    RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void readerBorrowsAndReturnsBook() {
        // 1. Глеб (id = 5) берёт «Преступление и наказание» (id = 9, в библиотеке один экземпляр)
        LoanResponse loan = client.post().uri("/api/loans")
                .header("X-User-Id", "5")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"bookId": 9}
                        """)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(LoanResponse.class)
                .returnResult()
                .getResponseBody();

        // 2. Свободных экземпляров больше нет
        client.get().uri("/api/books/9")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.available").isEqualTo(0);

        // ... 3. книга появилась в «моих», 4. возврат и повторный возврат → 409
    }
}
```

- `webEnvironment = RANDOM_PORT` — запустить **настоящий** сервер Tomcat на случайном свободном порту. Случайный — чтобы не конфликтовать с твоим запущенным приложением.
- `RestTestClient` — HTTP-клиент для тестов: отправляет настоящие запросы по сети и умеет проверять ответ (`expectStatus`, `expectBody`).
- Тест проходит путь пользователя целиком: взял книгу → видно, что экземпляров не осталось → книга в «моих» → вернул → вернуть второй раз нельзя.

**Сверка рабочего дерева после шага 7** · ветка `lesson-06-tests`

```text
polka/
├── pom.xml                                              шаг 1
└── src/test/java/dev/polka/
    ├── TestcontainersConfiguration.java                 шаг 2
    ├── PolkaApplicationTests.java                       шаг 2
    ├── service/
    │   ├── LoanServiceTest.java                         шаг 3
    │   └── BookServiceTest.java                         шаг 4
    ├── api/LoanApiControllerTest.java                   шаг 5
    ├── repository/
    │   ├── BookRepositoryTest.java                      шаг 6
    │   └── ReportRepositoryTest.java                    шаг 6
    └── LibraryFlowTest.java                             шаг 7
```

Сверь корень тестов в IDEA: `src/test/java`, а `LoanService.java` по-прежнему лежит в `src/main/java`. Для маршрута без Docker ориентируйся на тесты из шагов 3–5. После эксперимента на шаге 9 верни исходное условие в `LoanService`.

### Шаг 8. Запускаем все тесты

![Docker — доступен движок → ./mvnw test — запуск набора → Отчёт — есть ли падения.](../illustrations/06-tests/shag-8-zapuskaem-vse-testy.svg)

Из терминала:

```bash
./mvnw test
```

В конце должно быть:

```
[INFO] Tests run: 27, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

В IDEA: правый клик по папке `src/test/java` → **Run 'All Tests'**. Слева появится дерево тестов с зелёными галочками, а у параметризованных тестов — отдельная строка для каждого значения («на руках 0 → можно взять ещё одну», …).

> В начале вывода может появиться предупреждение `Mockito is currently self-attaching to enable the inline-mock-maker...`. Это не ошибка: Mockito сообщает, что в будущих версиях Java ему понадобится другая настройка подключения. На работу тестов не влияет.

### Шаг 9. Ломаем правило — тест должен упасть

![Все копии заняты — граничный случай → Ослабить условие — тест обнаружит ошибку → Вернуть проверку — тест проходит.](../illustrations/06-tests/shag-9-lomaem-pravilo-test-dolzhen-upast.svg)

Это главная проверка того, что тесты чего-то стоят. Открой `LoanService` и в проверке экземпляров поменяй `>=` на `>`:

```java
if (loans.countByBookIdAndReturnedAtIsNull(bookId) > book.getTotalCopies()) {   // было >=
```

Теперь можно взять книгу, даже когда выдано столько же экземпляров, сколько есть. Запусти `LoanServiceTest`. Упадёт тест `borrowRefusedWhenAllCopiesTaken`:

```
Expecting actual throwable to be an instance of:
  dev.polka.service.BusinessRuleException
but was:
  java.lang.NullPointerException: Cannot invoke "dev.polka.domain.Loan.getId()" because "loan" is null
```

Почему `NullPointerException`, а не просто «исключения не было»? Со сломанным условием сервис прошёл проверку и пошёл сохранять выдачу. А метод `save` у мока в этом тесте не настроен, поэтому вернул `null`, и на следующей строке `loan.getId()` упал. Тест ждал `BusinessRuleException`, получил другое — и честно сообщил об ошибке. **Правило сломано — тест покраснел.** Верни `>=`, запусти ещё раз — снова зелёный.

### Шаг 10. Покрытие

![Run with Coverage — пройти сценарии → LoanService — найти пропущенную ветку → Новый случай — проверить результат.](../illustrations/06-tests/shag-10-pokrytie.svg)

В IDEA: правый клик по `src/test/java` → **More Run/Debug → Run 'All Tests' with Coverage**. Справа откроется таблица с процентами по пакетам, а в коде появится подсветка: зелёные полосы слева — строки, которые выполнялись в тестах, красные — нет. Открой `LoanService` и убедись, что все ветки правил зелёные.

---

## Проверь себя

![Unit — без Spring. MVC — статус и тело. SQL — настоящий PostgreSQL.](../illustrations/06-tests/prover-sebya.svg)

- [ ] `./mvnw test` проходит: 27 тестов, 0 ошибок.
- [ ] Ты можешь объяснить, чем `LoanServiceTest` (unit) отличается от `BookRepositoryTest` (срез с базой) и `LibraryFlowTest` (сквозной).
- [ ] Сломанное правило (`>` вместо `>=`) поймал тест.
- [ ] Ты видела отчёт о покрытии.

## Сверься с готовым кодом

![Симптом — найти шаг урока → Папка code — открыть файл из этого шага → Сравнение — проверить разницу в поведении.](../illustrations/shared/sver-sya-s-gotovym-kodom.svg)

Все тесты урока — в [code/src/test/java](code/src/test/java). Можно запустить готовый проект целиком: открой папку `code` в IDEA и выполни `./mvnw test`.

## Частые ошибки

![Нет Docker — контейнер не стартует. Мок вернул null — проверь настройку. Неверный статус — посмотри тело ответа.](../illustrations/06-tests/chastye-oshibki.svg)

| Симптом | Причина | Что делать |
|---|---|---|
| `Could not find a valid Docker environment` | Docker не запущен | Запусти Docker Desktop и дождись Engine running |
| `UnnecessaryStubbingException` | Настроен `when(...)`, который тест не использует | Удали лишнюю настройку |
| `NullPointerException` в тесте сервиса | Мок вернул `null`, потому что метод не настроен | Настрой нужный `when(...).thenReturn(...)` |
| `No qualifying bean of type 'java.time.Clock'` в `@WebMvcTest` | Срез не подключает `@Configuration`-классы | `@Import(ClockConfig.class)` над тестом |
| `Failed to replace DataSource with an embedded database` | `@DataJpaTest` пытается подменить базу на H2 | `@AutoConfigureTestDatabase(replace = Replace.NONE)` |
| Импорты `@MockBean` / `@DataJpaTest` не находятся | Пакеты в Spring Boot 4 поменялись | `@MockitoBean` из `org.springframework.test.context.bean.override.mockito`; `@DataJpaTest` из `org.springframework.boot.data.jpa.test.autoconfigure` |

## Сохрани работу

![Ветка урока — сохранить коммиты → Pull request — проверить и слить → Локальная main — забрать изменения.](../illustrations/shared/sokhrani-rabotu.svg)

```bash
git add .  # подготовить изменения в корне проекта и его подпапках
# Сохранить подготовленные правки в локальной истории с сообщением после -m.
git commit -m "Тесты: unit-тесты правил выдачи (Mockito), MockMvc, репозитории на Testcontainers, сквозной сценарий"
git push -u origin lesson-06-tests  # отправить ветку на GitHub и связать её с удалённой веткой
```

Открой pull request и слей его в `main`. Запиши в `NOTES.md` про JUnit, Mockito и Testcontainers.

## Как рассказать на собеседовании

![Риск — выдать лишний экземпляр → Пример — последняя копия занята → Тест — сервис отклоняет выдачу.](../illustrations/06-tests/kak-rasskazat-na-sobesedovanii.svg)

> «В проекте три уровня тестов. Unit-тесты на JUnit и Mockito проверяют бизнес-правила выдачи без Spring и базы: репозитории заменены моками, время — фиксированным `Clock`, граничные значения лимита проверяю параметризованным тестом. Веб-слой тестирую через `@WebMvcTest` и MockMvc: коды ответов, заголовки, JSON и формат ошибок. Запросы к базе проверяю на настоящем PostgreSQL через Testcontainers — не на H2, потому что нативные запросы написаны под PostgreSQL. Плюс сквозной тест на реальном HTTP. Проверяла качество тестов так: ломала правило в коде и смотрела, что тест падает.»

**В резюме:** JUnit, Mockito, AssertJ, MockMvc, Testcontainers.

---

## Топ-10 вопросов с собеседований

![Unit — одно правило. Интеграция — стык компонентов. Сквозной тест — сценарий клиента.](../illustrations/06-tests/top-10-voprosov-s-sobesedovaniy.svg)

<details><summary>1. Зачем нужны тесты? Что такое пирамида тестов?</summary>

![Основание пирамиды составляют многочисленные быстрые unit-тесты. Выше — интеграционные тесты взаимодействия компонентов. На вершине — несколько сквозных сценариев.](../illustrations/06-tests/2-vidy-testov-i-piramida.svg)

Тесты ловят регрессии (новый код ломает старое поведение), дают уверенность при рефакторинге и документируют поведение. Пирамида: много быстрых unit-тестов в основании, меньше интеграционных, совсем немного сквозных (end-to-end) на вершине.
</details>

<details><summary>2. Чем unit-тест отличается от интеграционного?</summary>

![Unit — одно правило. Интеграция — стык компонентов. Сквозной тест — сценарий клиента.](../illustrations/06-tests/top-10-voprosov-s-sobesedovaniy.svg)

Unit-тест проверяет один класс в изоляции, его зависимости заменены моками, работает за миллисекунды. Интеграционный проверяет несколько компонентов вместе — код с базой, с HTTP, с конфигурацией Spring — и работает медленнее, зато ловит ошибки на стыках.
</details>

<details><summary>3. Что такое мок? Чем mock отличается от stub и spy?</summary>

![Stub — задаёт ответ. Mock — позволяет проверить вызов. Spy — оборачивает реальный объект.](../illustrations/06-tests/otvet-3-chto-takoe-mok-chem-mock-otlichaetsya-ot-stub-i-spy.svg)

Мок — объект-дублёр зависимости, поведение которого настраивается в тесте. Stub только возвращает заготовленные ответы; mock вдобавок позволяет проверить, как его вызывали (`verify`); spy — обёртка над настоящим объектом, у которой можно подменить отдельные методы. В Mockito: `@Mock`, `when(...).thenReturn(...)`, `verify(...)`, `@Spy`.
</details>

<details><summary>4. Как устроен хороший тест?</summary>

![Arrange — подготовить читателя → Act — вызвать метод → Assert — проверить результат.](../illustrations/06-tests/3-junit-kak-ustroen-test.svg)

Структура given — when — then (Arrange — Act — Assert): подготовка, одно действие, проверки. Один тест — одно поведение, понятное название, тесты не зависят друг от друга. `@BeforeEach` готовит свежее окружение перед каждым тестом.
</details>

<details><summary>5. Чем @SpringBootTest отличается от @WebMvcTest и @DataJpaTest?</summary>

![@WebMvcTest — контроллеры. @DataJpaTest — слой данных. @SpringBootTest — контекст приложения.](../illustrations/06-tests/8-testy-so-spring-ves-kontekst-ili-srez.svg)

`@SpringBootTest` поднимает всё приложение — полно, но медленно. `@WebMvcTest` — только веб-слой (контроллеры, обработчики ошибок, JSON), сервисы заменяются моками через `@MockitoBean`. `@DataJpaTest` — только JPA (сущности, репозитории, миграции), каждый тест в откатываемой транзакции.
</details>

<details><summary>6. Что такое MockMvc?</summary>

![MockMvc — собрать HTTP-запрос → Контроллер — вызов внутри процесса → andExpect — проверить статус и тело.](../illustrations/06-tests/9-mockmvc-zaprosy-bez-nastoyashchego-servera.svg)

Инструмент Spring для тестирования веб-слоя без запуска настоящего сервера: отправляет запрос прямо в DispatcherServlet и позволяет проверить ответ — статус, заголовки, тело (`jsonPath`).
</details>

<details><summary>7. Что такое Testcontainers? Почему не H2?</summary>

![Тест — запускает контейнер → PostgreSQL — принимает настоящий SQL → Проверка — сверяет строки результата.](../illustrations/06-tests/10-testcontainers-nastoyashchaya-baza-v-testakh.svg)

Библиотека, которая во время тестов запускает настоящие сервисы (PostgreSQL, Kafka и т. д.) в Docker-контейнерах. H2 — другая СУБД со своим диалектом SQL: тест на H2 может пройти, а на PostgreSQL упасть (и наоборот). Testcontainers даёт ту же базу, что в работе.
</details>

<details><summary>8. Что такое классы эквивалентности и граничные значения?</summary>

![Если у читателя две книги, третью можно взять при наличии экземпляра. При трёх книгах на руках следующая выдача отклоняется.](../illustrations/06-tests/6-test-dizayn-kakie-sluchai-proveryat.svg)

Приёмы тест-дизайна. Классы эквивалентности — группы входных значений, на которых программа ведёт себя одинаково; достаточно проверить по представителю из группы. Граничные значения — значения на границах групп (для «не больше 3» это 2 и 3), там чаще всего ошибки. В JUnit удобно проверять через `@ParameterizedTest`.
</details>

<details><summary>9. Что такое покрытие кода? Нужно ли 100%?</summary>

![Строка выполнена — попала в покрытие. Результат проверен — есть содержательный assert.](../illustrations/06-tests/11-pokrytie-koda.svg)

Процент строк (или веток) кода, выполненных во время тестов. Помогает найти непроверенные места, но 100% не цель: можно выполнить строку и ничего не проверить. Важнее качество проверок; хороший способ его оценить — сломать код и посмотреть, упадёт ли тест.
</details>

<details><summary>10. Как протестировать код, который зависит от текущего времени?</summary>

![Clock.fixed — выбрать момент → LoanService — считает дату возврата → Проверка — ровно через 14 дней.](../illustrations/06-tests/7-kak-testirovat-kod-so-vremenem.svg)

Не вызывать `LocalDateTime.now()` напрямую, а внедрить `java.time.Clock` как зависимость. В работе — системные часы, в тесте — `Clock.fixed(...)` с известным временем. Тот же приём для всего, что мешает тестам: случайные числа, внешние сервисы.
</details>

---

Дальше: [Урок 07. Spring Security](../07-security/LESSON.md)
