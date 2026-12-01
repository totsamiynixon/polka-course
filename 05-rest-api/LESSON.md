# Урок 05. Сервисы и REST API

![Как «Полка» выдаёт книгу. От запроса читателя до записи о выдаче.](../illustrations/05-rest-api/cover.svg)

> **Зачем для собеседования:** REST, HTTP-методы и коды ответов, слои приложения, `@Transactional`, DTO, валидация и обработка ошибок — стандартный набор вопросов на любом собеседовании по Spring. Здесь же отчёт на `JdbcClient` (JDBC есть в вакансиях), логи и сравнение REST с SOAP.
> **Время:** 5–6 часов. Самый большой урок — можно разбить на два вечера: теория и шаги 1–7, потом шаги 8–15.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

![Запрос читателя — взять книгу → LoanService — проверить правила → Ответ API — выдача или ошибка.](../illustrations/05-rest-api/chto-sdelaem.svg)

- Разложим код по слоям: контроллеры, сервисы, репозитории.
- Напишем все правила библиотеки в сервисах: выдача, возврат, лимиты.
- Разберёмся, как работает `@Transactional`.
- Сделаем REST API для книг и выдач с правильными кодами ответов.
- Научимся проверять входные данные и возвращать ошибки в едином формате.
- Подключим Swagger — документацию API, в которой можно пробовать запросы.
- Проверим API живыми запросами в Postman или curl — на выбор. Для Postman есть готовая коллекция запросов с автоматическими проверками.
- Напишем отчёт на `JdbcClient` и добавим логи.

К концу урока у «Полки» будет настоящий API: через него можно добавить книгу, взять её, упереться в лимит, вернуть книгу — и на каждое действие получить понятный ответ.

---

## Часть 1. Теория

![HTTP-слой — формат запроса → Сервис — правила библиотеки → Репозиторий — доступ к базе.](../illustrations/05-rest-api/chast-1-teoriya.svg)

> Около часа чтения.

### 1. Слои приложения: кто за что отвечает

![Контроллер — разбирает запрос → Сервис — проверяет условия → Репозиторий — читает и пишет.](../illustrations/05-rest-api/1-sloi-prilozheniya-kto-za-chto-otvechaet.svg)

Посмотрим на ресторан. **Официант** принимает заказ у гостя и приносит блюдо, но сам не готовит. **Повар** готовит по рецептам и знает, что бифштекс не жарят без соли, но с гостями не разговаривает. **Кладовщик** выдаёт продукты со склада и не знает ничего ни о гостях, ни о рецептах. Каждый занят своим делом, поэтому ресторан работает.

Бэкенд устроен так же — слоями:

```
      HTTP-запрос
          │
┌─────────▼──────────┐
│  Контроллер (api/) │  «официант»: принимает HTTP-запрос, проверяет формат,
│                    │  вызывает сервис, упаковывает ответ (JSON, код статуса)
└─────────┬──────────┘
┌─────────▼──────────┐
│  Сервис (service/) │  «повар»: бизнес-правила — нельзя больше 3 книг,
│                    │  нельзя взять, если все экземпляры на руках
└─────────┬──────────┘
┌─────────▼──────────┐
│Репозиторий (repo/) │  «кладовщик»: достаёт и сохраняет данные в базе
└─────────┬──────────┘
          ▼
      PostgreSQL
```

Правила, которые важно соблюдать:

- **Контроллер не содержит бизнес-логики.** Никаких «если книг больше трёх» в контроллере — только вызов сервиса.
- **Сервис ничего не знает про HTTP.** Он не возвращает коды статуса и не читает заголовки. Благодаря этому один и тот же сервис вызывают и REST API, и веб-страницы (урок 08), и тесты (урок 06).
- **Зависимости идут только вниз:** контроллер → сервис → репозиторий. Репозиторий не вызывает сервис, сервис не вызывает контроллер.

Зачем всё это? Каждое правило написано в **одном** месте. Логику можно тестировать без HTTP и без базы. А когда что-то ломается, сразу понятно, в каком слое искать.

### 2. Правила «Полки» и где они живут

![Выдача — проверка в сервисе. Можно взять — есть экземпляр и лимит. Отказ — лимит или повтор книги.](../illustrations/05-rest-api/2-pravila-polki-i-gde-oni-zhivut.svg)

Все правила библиотеки будут в двух сервисах:

**`LoanService`** (выдачи):

1. Взять можно, только если свободен хотя бы один экземпляр.
2. У одного читателя на руках не больше **3** книг.
3. Одну и ту же книгу нельзя взять второй раз, пока не вернул первую.
4. Срок — **14 дней**; после него выдача считается просроченной.
5. Вернуть книгу может только тот, кто её взял, или администратор. Вернуть дважды нельзя.

**`BookService`** (каталог):

6. Нельзя уменьшить число экземпляров ниже числа выданных сейчас.
7. Книгу, которая у кого-то на руках, удалить нельзя. При удалении свободной книги удаляется и история её выдач.

### 3. Исключения как часть логики

![Сервис — обнаружил нарушение → Исключение — указывает причину → Обработчик API — выбирает HTTP-статус.](../illustrations/05-rest-api/3-isklyucheniya-kak-chast-logiki.svg)

Что должен сделать сервис, если правило нарушено? Вернуть `null`? Вернуть `false`? Плохие варианты: вызывающий код может забыть проверить результат, а из `false` непонятно, **какое** правило нарушено.

Правильно — **бросить исключение** с понятным сообщением. Для «Полки» заведём три своих исключения, по смыслу ошибки:

| Исключение | Когда | Во что превратится в API |
|---|---|---|
| `NotFoundException` | Книги или выдачи с таким id нет | `404 Not Found` |
| `BusinessRuleException` | Нарушено правило: лимит, нет экземпляров | `409 Conflict` |
| `ForbiddenException` | Действие запрещено этому пользователю: вернуть чужую книгу | `403 Forbidden` |

Все три наследуем от **`RuntimeException`** — это **непроверяемые** (unchecked) исключения. Почему не от `Exception`?

- **Проверяемые** (checked) исключения компилятор заставляет объявлять в `throws` каждого метода по цепочке вызовов — это много шума.
- **`@Transactional` по умолчанию откатывает транзакцию только при непроверяемом исключении.** С проверяемым исключением данные, записанные до ошибки, сохранились бы. Подробнее — в разделе 4.

Сервис бросает исключение и больше ни о чём не думает. Превращать его в HTTP-ответ будет отдельный класс — обработчик ошибок (раздел 10).

### 4. @Transactional: что делает и где подводные камни

![Вызов через прокси — начать транзакцию → Сервис — проверки и запись → Завершение — commit либо rollback.](../illustrations/05-rest-api/4-transactional-chto-delaet-i-gde-podvodnye-kamni.svg)

Выдача книги — это несколько операций с базой: найти читателя, найти книгу, посчитать его выдачи, посчитать выданные экземпляры, записать выдачу. Все они должны пройти **в одной транзакции**. Если что-то упадёт посередине, в базе не должно остаться «половины» выдачи. Вспомни ACID из урока 02.

Писать `BEGIN` и `COMMIT` руками не нужно. Достаточно повесить на метод аннотацию:

```java
@Transactional
public Loan borrow(Long userId, Long bookId) {
    ...
}
```

**Как это работает.** Spring создаёт вокруг бина `LoanService` **прокси** — объект-обёртку, который выглядит как сервис. Когда контроллер вызывает `loanService.borrow(...)`, на самом деле он вызывает прокси:

```
контроллер ──▶ прокси LoanService ──▶ настоящий LoanService.borrow()
                   │                          │
                   │ 1. начать транзакцию     │
                   │                          │ 2. наш код
                   │ 3. всё хорошо → COMMIT   │
                   │    исключение → ROLLBACK │
```

Прокси открывает транзакцию, вызывает наш метод, а после него фиксирует (COMMIT) или откатывает (ROLLBACK) изменения.

**Что важно знать (это спрашивают):**

- **Откат по умолчанию только при `RuntimeException` и `Error`.** При проверяемом исключении Spring сделает COMMIT. Изменить можно так: `@Transactional(rollbackFor = Exception.class)`.
- **`readOnly = true`** — транзакция только для чтения. Hibernate не следит за изменениями объектов, это немного быстрее и защищает от случайной записи. Ставим на методы, которые только читают.
- **Вызов изнутри класса не работает (self-invocation).** Если один метод сервиса вызывает другой метод **того же** сервиса с `@Transactional`, вызов идёт мимо прокси, и аннотация на втором методе не срабатывает:

  ```java
  public void a() {
      b();          // вызов напрямую, не через прокси — @Transactional у b() НЕ сработает
  }

  @Transactional
  public void b() { ... }
  ```

- **`@Transactional` на `private`-методе не работает:** прокси не может перехватить приватный вызов.
- **Где ставить:** на методах **сервисов**. Транзакция должна охватывать всю бизнес-операцию целиком.

### 5. Часы как зависимость (Clock)

![Clock в сервисе — источник времени. Рабочий запуск — системные часы. Тест — фиксированный момент.](../illustrations/05-rest-api/5-chasy-kak-zavisimost-clock.svg)

В правилах есть время: «вернуть через 14 дней», «выдача просрочена». Если брать время через `LocalDateTime.now()`, как проверить в тесте, что срок — ровно 14 дней? Тест выполняется в неизвестный момент, «сейчас» всё время меняется.

Решение — сделать часы **зависимостью**, как репозиторий. Создадим бин `java.time.Clock`, внедрим его в сервис и будем брать время так: `LocalDateTime.now(clock)`. В работающем приложении это обычные системные часы. А в тесте (урок 06) подставим **«замороженные» часы**, у которых всегда 1 октября 2026, 10:00, и проверим точную дату возврата: 15 октября, 10:00.

Это пример общего принципа: всё, что мешает тестировать (время, случайные числа, внешние сервисы), выносят в зависимости, чтобы в тесте их можно было подменить.

### 6. REST: как устроено API

![GET /api/books — читать каталог. POST /api/loans — оформить выдачу.](../illustrations/05-rest-api/6-rest-kak-ustroeno-api.svg)

**API** (Application Programming Interface) — набор «ручек», через которые программы общаются друг с другом. Наш бэкенд даёт API, а пользоваться им будут фронтенд, мобильное приложение, Postman, тесты.

**REST** — самый распространённый стиль построения API поверх HTTP. Его идеи:

1. **Всё — ресурсы с адресами.** Книги — `/api/books`, конкретная книга — `/api/books/5`, выдачи — `/api/loans`. Адрес называет **что**, а не **что сделать**: `/api/books/5`, а не `/api/getBook?id=5`.
2. **Действие задаётся HTTP-методом:**

   | Метод | Смысл | В «Полке» |
   |---|---|---|
   | `GET` | Получить | `GET /api/books/5` — книга №5 |
   | `POST` | Создать | `POST /api/books` + JSON — добавить книгу |
   | `PUT` | Заменить целиком | `PUT /api/books/5` + JSON — изменить все поля книги |
   | `PATCH` | Изменить частично | (у нас нет) — поменять только одно поле |
   | `DELETE` | Удалить | `DELETE /api/books/5` |

   Действия, которые не ложатся на CRUD (создать, прочитать, изменить, удалить), оформляют как подресурс: `POST /api/loans/12/return` — «вернуть выдачу 12».
3. **Сервер не хранит состояние клиента между запросами (stateless).** Каждый запрос несёт всё, что нужно для его обработки, включая «кто я». Поэтому сервер легко масштабировать: любой запрос может обработать любая копия приложения.
4. **Результат сообщается кодом статуса.**

**Идемпотентность** — важное понятие, его спрашивают. Метод идемпотентный, если повторный такой же запрос не меняет результат:

- `GET` — сколько ни читай, данные не меняются;
- `PUT /api/books/5` с одним и тем же JSON — после первого раза книга уже такая, второй раз ничего не изменит;
- `DELETE /api/books/5` — после первого раза книги нет, второй раз её тоже не будет;
- **`POST` — не идемпотентный:** два одинаковых `POST /api/loans` создадут две выдачи.

Зачем это знать? Если сеть оборвалась и клиент не получил ответ, идемпотентный запрос можно безопасно повторить. А повторный `POST` может создать дубль.

### 7. Коды ответов — какой когда

![201 — ресурс создан. 404 — ресурс не найден. 409 — конфликт с текущим состоянием.](../illustrations/05-rest-api/7-kody-otvetov-kakoy-kogda.svg)

| Код | Название | Когда | Пример в «Полке» |
|---|---|---|---|
| **200** | OK | Всё хорошо, в ответе данные | `GET /api/books/1` |
| **201** | Created | Создан новый ресурс. В заголовке `Location` — его адрес | `POST /api/loans` → `Location: /api/loans/9` |
| **204** | No Content | Всё хорошо, показывать нечего | `DELETE /api/books/11` |
| **400** | Bad Request | Запрос неправильный: не прошла валидация, кривой JSON | пустое название книги |
| **401** | Unauthorized | Не представился или неверный пароль | урок 07 |
| **403** | Forbidden | Представился, но нельзя | вернуть чужую книгу |
| **404** | Not Found | Нет такого ресурса | `GET /api/books/999` |
| **409** | Conflict | Запрос правильный, но конфликтует с текущим состоянием | все экземпляры на руках |
| **500** | Internal Server Error | Ошибка на сервере, баг | необработанное исключение |

Простое правило: **4xx — клиент сделал что-то не так, 5xx — сервер сломался.** Хорошее API никогда не отвечает 500 на ошибки клиента.

Частый вопрос: **чем 400 отличается от 409?** 400 — запрос сам по себе кривой: неправильный формат, не заполнено поле. 409 — запрос правильный, но сейчас выполнить его нельзя из-за состояния данных. «Взять книгу №1» — корректный запрос, но все экземпляры на руках. Завтра этот же запрос может пройти.

### 8. DTO: почему наружу не отдают сущности

![Сущность Loan — связи и состояние → LoanResponse — поля для клиента → JSON — публичный формат.](../illustrations/05-rest-api/8-dto-pochemu-naruzhu-ne-otdayut-sushchnosti.svg)

Контроллер мог бы возвращать сущности (`User`, `Loan`) прямо в JSON. Но так делать нельзя, и это частый вопрос на собеседовании. Три причины:

1. **Утечка данных.** У `User` есть поле `password`. Вернёшь сущность — хэш пароля уйдёт в ответ API всем желающим.
2. **Ленивые связи.** Jackson, превращая `Loan` в JSON, полезет в `loan.getUser()`. А там заглушка Hibernate, и получится либо `LazyInitializationException`, либо лишние запросы, либо ошибка сериализации прокси.
3. **API привязан к базе.** Переименовала колонку — сломались все клиенты API. API — это договор с клиентами, и он должен меняться осознанно, а не при каждом рефакторинге таблиц.

Поэтому для входа и выхода API делают отдельные классы — **DTO** (Data Transfer Object, «объект для передачи данных»). Это простые классы только с данными. Мы делаем их через `record`:

```java
public record LoanResponse(Long id, Long bookId, String bookTitle, Long userId,
                           String userName, LocalDateTime dueAt, boolean overdue) {

    public static LoanResponse from(Loan loan, LocalDateTime now) {   // перекладываем из сущности
        return new LoanResponse(loan.getId(), loan.getBook().getId(), loan.getBook().getTitle(),
                loan.getUser().getId(), loan.getUser().getName(), loan.getDueAt(), loan.isOverdue(now));
    }
}
```

Мы сами решаем, какие поля видит клиент: хэша пароля здесь нет и быть не может.

### 9. Валидация входных данных

![JSON — данные книги → @Valid — проверка полей → Ошибка ввода — 400 с описанием.](../illustrations/05-rest-api/9-validatsiya-vkhodnykh-dannykh.svg)

Клиент может прислать что угодно: пустое название, минус пять экземпляров, год 3000. Проверять каждое поле через `if` в контроллере — много однообразного кода. Для этого есть стандарт **Bean Validation** (часть Jakarta EE): правила пишутся аннотациями прямо на полях DTO.

```java
public record BookRequest(
        @NotBlank(message = "Укажите название") String title,
        @NotNull @Min(value = 1, message = "Нужен хотя бы один экземпляр") Integer totalCopies) {
}
```

| Аннотация | Проверяет |
|---|---|
| `@NotNull` | Значение не `null` |
| `@NotBlank` | Строка не `null`, не пустая и не из одних пробелов |
| `@Size(min, max)` | Длина строки или размер коллекции |
| `@Min`, `@Max`, `@Positive` | Границы числа |
| `@Email` | Похоже на email |
| `@Pattern(regexp)` | Совпадает с регулярным выражением |

Сами по себе аннотации ничего не делают. Проверку включает **`@Valid`** перед параметром контроллера:

```java
public ResponseEntity<BookResponse> create(@Valid @RequestBody BookRequest request) { ... }
```

Если хоть одно правило нарушено, Spring **даже не вызовет** метод контроллера: он бросит исключение `MethodArgumentNotValidException`, и клиент получит 400 со списком ошибок по полям. Как именно — в следующем разделе.

### 10. Обработка ошибок: один формат на всё API

![Исключение — NotFoundException → ApiErrorHandler — назначает статус → ProblemDetail — описание ошибки.](../illustrations/05-rest-api/10-obrabotka-oshibok-odin-format-na-vse-api.svg)

Сервисы бросают исключения. Если ничего не делать, Spring превратит любое наше исключение в `500 Internal Server Error` — «сервер сломался». А ведь «нет такой книги» — это 404, «лимит» — 409.

Писать `try/catch` в каждом методе каждого контроллера — много повторяющегося кода. Вместо этого делают **один** класс-обработчик на всё API:

```java
@RestControllerAdvice(basePackages = "dev.polka.api")   // для всех контроллеров пакета api
public class ApiErrorHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(NotFoundException.class)            // поймать это исключение где угодно в API
    public ProblemDetail handleNotFound(NotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
    ...
}
```

- **`@RestControllerAdvice`** — класс-помощник для контроллеров. `@ExceptionHandler(...)` внутри него ловит исключение, откуда бы оно ни вылетело: из контроллера, сервиса, репозитория.
- **`ProblemDetail`** — стандартный формат ошибки (RFC 9457). Клиенты заранее знают, где искать описание:

  ```json
  {
    "title": "Conflict",
    "status": 409,
    "detail": "Все экземпляры «Чистый код» сейчас на руках",
    "instance": "/api/loans"
  }
  ```

- **`extends ResponseEntityExceptionHandler`** — зачем наследоваться? Кроме наших исключений, есть стандартные ошибки Spring: кривой JSON, нет обязательного заголовка, `id=abc` вместо числа. `ResponseEntityExceptionHandler` уже умеет превращать их все в `ProblemDetail`. Мы наследуем это умение и дописываем свои исключения. Без наследования стандартные ошибки приходили бы в другом формате, и у API было бы два формата ошибок. (Есть ещё настройка `spring.mvc.problemdetails.enabled`, но с ней обработчик Spring перехватывает ошибки валидации раньше нашего, и список ошибок по полям пропадает. Мы это проверили.)

### 11. Постраничный вывод (пагинация)

![page = 0 — первая страница. size = 3 — до трёх книг. items — книги этой страницы.](../illustrations/05-rest-api/11-postranichnyy-vyvod-paginatsiya.svg)

В каталоге может быть сто тысяч книг. Отдавать их все одним ответом — долго и бессмысленно: человек всё равно смотрит первые двадцать. Поэтому списки отдают **страницами**: `GET /api/books?page=0&size=20` — первая страница по 20 книг.

- **`PageRequest.of(page, size)`** — «какая страница и сколько на ней». Страницы нумеруются с нуля.
- **`Page<T>`** — что вернул репозиторий: элементы страницы плюс общее число элементов и страниц.
- Отдаём клиенту свой DTO `PageResponse` с полями `items`, `page`, `size`, `totalItems`, `totalPages`. Клиенту так удобно нарисовать «страница 1 из 4».

И защита от дурака: клиент может попросить `size=1000000`. Поэтому сервис ограничивает размер страницы: от 1 до 100.

### 12. Swagger и OpenAPI: документация, в которой можно нажимать

![Контроллеры — маршруты и DTO → OpenAPI — описание API → Swagger UI — форма для запросов.](../illustrations/05-rest-api/12-swagger-i-openapi-dokumentatsiya-v-kotoroy-mozhno-nazhimat.svg)

**OpenAPI** — стандарт описания REST API: какие есть адреса, какие у них параметры, что они принимают и возвращают. **Swagger UI** — веб-страница, которая показывает это описание красиво и даёт отправлять запросы прямо из браузера.

Писать описание вручную не нужно. Библиотека **springdoc-openapi** сама читает наши контроллеры и DTO и генерирует его. Достаточно подключить зависимость и открыть http://localhost:8080/swagger-ui.html. Документация всегда совпадает с кодом, потому что создаётся из него.

### 13. Чем проверять API руками: Swagger, Postman, curl

![Swagger UI — запрос по описанию. Postman — коллекция сценариев. curl — команда в терминале.](../illustrations/05-rest-api/13-chem-proveryat-api-rukami-swagger-postman-curl.svg)

Написала эндпоинт — отправь запрос и посмотри, что ответит сервер. Это приходится делать постоянно. Браузер тут почти бесполезен: из адресной строки он умеет отправлять только `GET`. А нам нужны `POST` с JSON в теле, заголовок `X-User-Id`, `PUT` и `DELETE`. Для этого есть три инструмента, и в работе ты встретишь все три.

**Swagger UI** — страница документации внутри нашего же приложения (раздел 12). Удобно посмотреть, какие вообще есть адреса и что они принимают, и отправить пробный запрос. Но запросы в нём не сохраняются: обновила страницу — вводи всё заново.

**Postman** — отдельная программа, своего рода «браузер для API». Каждый запрос открывается во вкладке, где всё заполняется по полям:

```
[ POST ▾ ] [ http://localhost:8080/api/loans                     ] [ Send ]
  Params | Authorization | Headers | Body | Scripts | Settings
  Headers:  X-User-Id = 2
  Body:     raw, JSON → {"bookId": 5}
──────────────────────────────────────────────────────────────────────────
  Body | Cookies | Headers | Test Results              201 Created · 45 ms
  { "id": 9, "bookId": 5, "bookTitle": "Паттерны ...", "userName": "Анна", ... }
```

Сверху — запрос: метод, адрес и вкладки для параметров, заголовков и тела. Снизу — ответ: код статуса, тело и заголовки. Чем Postman лучше Swagger:

- **Коллекции.** Запросы сохраняются и раскладываются по папкам: «Каталог», «Выдачи», «Ошибки». Завтра не нужно вспоминать, что ты отправляла вчера: открыла запрос и нажала **Send**.
- **Переменные.** Адрес сервера записывают один раз в переменную `baseUrl`, а в запросах пишут `{{baseUrl}}/api/books`. Переедет сервер на другой порт — поменяешь одно место, а не сорок запросов.
- **Проверки ответа.** К запросу можно приложить маленький скрипт: «статус должен быть 201». После **Send** Postman покажет во вкладке **Test Results**, прошла проверка или нет. А кнопка **Run** прогоняет всю коллекцию подряд. Получается проверка всего API одним кликом.
- **Обмен.** Коллекцию можно сохранить в файл `.json` и отдать коллеге или положить в репозиторий. Так делают во многих командах: новичок импортирует коллекцию и сразу может «потрогать» API.

**curl** — консольная программа: один запрос — одна команда.

```bash
curl -s -i -X POST http://localhost:8080/api/loans \
     -H "Content-Type: application/json" -H "X-User-Id: 2" -d '{"bookId":5}'
```

Окон и кнопок нет, зато curl есть везде: на любом сервере, в Docker-контейнере, в CI. Команду легко переслать коллеге в чат, и у него она сработает точно так же. Поэтому curl-команды встречаются почти в любой документации к API.

Как читать curl-команду и где то же самое в Postman:

| curl | Что значит | В Postman |
|---|---|---|
| `-X POST` | Метод. Без `-X` curl отправляет `GET`, а если есть `-d` — `POST` | Список методов слева от адреса |
| `http://localhost:8080/...` | Адрес | Строка адреса |
| `-H "X-User-Id: 2"` | Заголовок запроса | Вкладка **Headers** |
| `-d '{"bookId":5}'` | Тело запроса | Вкладка **Body** → **raw** → **JSON** |
| `-G --data-urlencode "query=код"` | Параметр в адресе (`?query=код`), с правильной кодировкой русских букв | Вкладка **Params** |
| `-u anna@polka.dev:password` | Логин и пароль (урок 07) | Вкладка **Authorization** → **Basic Auth** |
| `-i` | Показать не только тело, но и статус с заголовками ответа | Показывает всегда |
| `-s` | Не показывать полосу загрузки | — |

Postman умеет переводить одно в другое. **Import** → вставь текст curl-команды — получится готовый запрос. И обратно: значок **`</>`** (*Code*) справа от запроса покажет его в виде curl-команды.

**Что выбрать?** В курсе каждая проверка дана в двух вариантах: командой curl и в готовой коллекции Postman. Не можешь решить — бери Postman: он нагляднее, а Postman в резюме — привычная строчка для любого бэкендера и тестировщика. Но curl-команды научись хотя бы читать: они встретятся тебе в любой документации.

### 14. JdbcClient: SQL без Hibernate

![SQL отчёта — задать параметры → JdbcClient — выполнить запрос → Проекция — строка отчёта.](../illustrations/05-rest-api/14-jdbcclient-sql-bez-hibernate.svg)

Для отчёта «самые популярные книги» сущности не нужны, нужны только цифры. Писать такой запрос через Hibernate неудобно, а на чистом JDBC много рутины (урок 04). **`JdbcClient`** — тонкая обёртка Spring над JDBC, золотая середина:

```java
return jdbc.sql("""
                SELECT b.id, b.title, b.author, COUNT(l.id) AS times_borrowed
                FROM books b JOIN loans l ON l.book_id = b.id
                GROUP BY b.id ORDER BY times_borrowed DESC LIMIT :limit
                """)
        .param("limit", limit)          // именованный параметр — защита от инъекций, как в PreparedStatement
        .query(PopularBook.class)       // разложить строки результата по полям record
        .list();
```

Соединение из пула он берёт сам, параметры подставляет безопасно, ресурсы закрывает сам, строки превращает в объекты. Колонку `times_borrowed` он сам сопоставит с полем `timesBorrowed` record'а.

Если на собеседовании спросят «вы работали с JDBC?», отвечай так: *«Да, понимаю, как устроен чистый JDBC: Connection, PreparedStatement, ResultSet. В проекте основная работа идёт через JPA, а отчёты написаны через JdbcClient»*.

### 15. Логи

![Событие — книгу вернули → Logger — уровень INFO → Консоль — запись с id выдачи.](../illustrations/05-rest-api/15-logi.svg)

Приложение работает на сервере, где нет ни отладчика, ни тебя рядом. Узнать, что происходило, когда пользователь пожаловался на ошибку, можно только по **логам** — записям, которые приложение пишет по ходу работы.

В Java стандартом стал **SLF4J** — единый интерфейс для логирования. Под ним работает конкретная библиотека (в Spring Boot — Logback). Код выглядит так:

```java
private static final Logger log = LoggerFactory.getLogger(LoanService.class);

log.info("Выдача #{}: пользователь {} взял книгу {}, вернуть до {}", loan.getId(), userId, bookId, dueAt);
```

`{}` — места для параметров. Не склеивай строку сама (`"Выдача #" + id + ...`): если уровень `INFO` выключен, SLF4J даже не будет собирать текст сообщения, и это экономит ресурсы.

**Уровни логирования** — от самого подробного к самому важному:

| Уровень | Для чего |
|---|---|
| `TRACE` | Очень подробные детали, обычно выключен |
| `DEBUG` | Отладочная информация (у нас так выводится SQL Hibernate) |
| `INFO` | Важные бизнес-события: книгу выдали, книгу вернули |
| `WARN` | Что-то странное, но приложение работает |
| `ERROR` | Ошибка, которую нужно разбирать |

Уровень настраивается для каждого пакета в `application.yml`: `logging.level.org.hibernate.SQL: debug`.

**Что нельзя писать в лог:** пароли, токены, номера карт и другие персональные данные. Логи читают многие люди, и хранятся они долго.

### 16. REST или SOAP

![REST — ресурсы и методы HTTP. SOAP — сообщение в XML-конверте.](../illustrations/05-rest-api/16-rest-ili-soap.svg)

В одной из вакансий упоминается SOAP (JAX-WS). Это другой, более старый способ делать API.

**SOAP** — протокол, в котором всё общение идёт в XML-«конвертах» строго определённой формы, а контракт API описывается специальным XML-файлом **WSDL**. Так выглядит запрос «дай книгу 5» в SOAP:

```xml
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
  <soap:Body>
    <getBook xmlns="http://polka.dev/library">
      <id>5</id>
    </getBook>
  </soap:Body>
</soap:Envelope>
```

А в REST то же самое — просто `GET /api/books/5`.

| | REST | SOAP |
|---|---|---|
| Формат | Обычно JSON, может быть любой | Только XML |
| Контракт | Необязателен (OpenAPI по желанию) | Обязателен: WSDL |
| Транспорт | HTTP | Обычно HTTP, но бывает и другой |
| Сложность | Проще, легче | Тяжелее, строже, много стандартов (безопасность, транзакции) |
| Где встречается | Почти все новые системы | Банки, госсистемы, старые корпоративные интеграции |

На собеседовании: *«В проекте делала REST. SOAP не использовала, но знаю, что это протокол с XML-сообщениями и обязательным контрактом WSDL. В Java для него есть стандарт JAX-WS, в Spring — модуль Spring Web Services. SOAP чаще встречается в банковских и корпоративных интеграциях»*.

### 17. Временная заглушка: заголовок X-User-Id

![Клиент — передаёт X-User-Id → Контроллер — читает номер → Урок 07 — личность проверит сервер.](../illustrations/05-rest-api/17-vremennaya-zaglushka-zagolovok-x-user-id.svg)

Чтобы взять книгу, API должен знать, **кто** её берёт. Вход по паролю мы сделаем только в уроке 07. Пока клиент сам сообщает свой id в заголовке запроса: `X-User-Id: 2`.

Это **намеренно дырявое решение**: сервер не может проверить заголовок, и любой может написать `X-User-Id: 1` и стать администратором. Запомни эту проблему. В уроке 07 мы закроем её настоящей аутентификацией, и ты сможешь объяснить, зачем она нужна.

---

## Часть 2. Практика

![Правила — написать сервис → Маршрут — подключить контроллер → Проверка — вызвать API.](../illustrations/05-rest-api/chast-2-praktika.svg)

### Шаг 0. Ветка под урок

![main — перейти в основную ветку → git pull — забрать изменения → lesson-05-rest-api — создать ветку урока.](../illustrations/05-rest-api/shag-0-vetka-pod-urok.svg)

```bash
git switch main && git pull  # перейти на main и при успехе забрать изменения с GitHub
git switch -c lesson-05-rest-api  # создать от main ветку этого урока и перейти в неё
```

### Шаг 1. Уборка после урока 04

![Песочницы — учебные запуски из урока 04 → Удалить из проекта — JdbcPlayground и JpaPlayground → Запуск — без экспериментов.](../illustrations/05-rest-api/shag-1-uborka-posle-uroka-04.svg)

Песочницы и приветствие сделали своё дело. Удали:

- пакеты `dev.polka.hello` и `dev.polka.playground` целиком;
- метод `findAllWithBookAndUser` из `LoanRepository`;
- блок `polka:` с `greeting` из `application.yml`.

### Шаг 2. Зависимости

![Validation — проверка DTO. springdoc — описание HTTP API.](../illustrations/05-rest-api/shag-2-zavisimosti.svg)

📋 **Можно скопировать** в `pom.xml` ([готовый pom](code/pom.xml)):

```xml
<!-- Bean Validation: аннотации @NotBlank, @Min, @Size и проверка через @Valid -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>

<!-- Swagger UI: документация API по адресу /swagger-ui.html.
     Это не часть Spring Boot, поэтому версию указываем сами -->
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>3.1.1</version>
</dependency>
```

Перезагрузи Maven-проект в IDEA.

### Шаг 3. Методы в сущностях

![Book — изменить данные книги. Loan — отметить возврат.](../illustrations/05-rest-api/shag-3-metody-v-sushchnostyakh.svg)

⌨️ **Набери руками.** Сущностям нужно уметь меняться — но через осмысленные методы, а не сеттеры.

В `Book`:

```java
public void update(String title, String author, Integer publishedYear, int totalCopies) {
    this.title = title;
    this.author = author;
    this.publishedYear = publishedYear;
    this.totalCopies = totalCopies;
}
```

В `Loan`:

```java
public void markReturned(LocalDateTime now) {
    this.returnedAt = now;
}
```

### Шаг 4. Новые запросы в репозиториях

![Запрос к выдачам — сколько книг на руках → Число — сравнить с лимитом → Сервис — решить вопрос о выдаче.](../illustrations/05-rest-api/shag-4-novye-zaprosy-v-repozitoriyakh.svg)

⌨️ **Набери руками** новые методы `LoanRepository` ([готовый файл](code/src/main/java/dev/polka/repository/LoanRepository.java)):

```java
// выдана ли эта книга этому читателю прямо сейчас
boolean existsByUserIdAndBookIdAndReturnedAtIsNull(Long userId, Long bookId);

// одна выдача сразу с книгой и читателем — чтобы потом не упасть с LazyInitializationException
@Query("""
        select l from Loan l
        join fetch l.book
        join fetch l.user
        where l.id = :id
        """)
Optional<Loan> findWithDetailsById(@Param("id") Long id);

// просроченные: не возвращены и срок прошёл
@Query("""
        select l from Loan l
        join fetch l.book
        join fetch l.user
        where l.returnedAt is null and l.dueAt < :now
        order by l.dueAt
        """)
List<Loan> findOverdue(@Param("now") LocalDateTime now);

// удалить всю историю выдач книги одним запросом.
// @Modifying — это изменяющий запрос (DELETE/UPDATE), а не SELECT
@Modifying
@Query("delete from Loan l where l.book.id = :bookId")
void deleteAllByBookId(@Param("bookId") Long bookId);
```

Обрати внимание: **все** запросы выдач делают `join fetch` книги и читателя. Выдачи потом превращаются в JSON, где нужны и название книги, и имя читателя. Раз `open-in-view` выключен, всё нужное должно быть загружено заранее.

В `BookRepository` добавь метод `findAvailabilityById(Long id)`. Это тот же запрос, что `search`, только для одной книги. 📋 **SQL можно скопировать** из [готового файла](code/src/main/java/dev/polka/repository/BookRepository.java).

### Шаг 5. Исключения

![NotFoundException — нет книги. BusinessRuleException — нарушено правило. ForbiddenException — чужая выдача.](../illustrations/05-rest-api/shag-5-isklyucheniya.svg)

Создай пакет `dev.polka.service` и три класса исключений ([готовые файлы](code/src/main/java/dev/polka/service)). ⌨️ **Набери руками** — это короткие классы:

```java
/** Запрошенного объекта нет. В API превращается в 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
```

`BusinessRuleException` (409) и `ForbiddenException` (403) — точно такие же, только с другими именами.

### Шаг 6. Часы

![ClockConfig — объявляет @Bean → Clock — передаётся в сервис → now(clock) — дата операции.](../illustrations/05-rest-api/shag-6-chasy.svg)

Создай пакет `dev.polka.config` и класс `ClockConfig`. ⌨️ **Набери руками** — это пример объявления бина через `@Bean`:

```java
@Configuration
public class ClockConfig {

    // Часы приложения. Сервисы берут время отсюда, а не из LocalDateTime.now(),
    // чтобы в тестах можно было подставить «замороженные» часы.
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
```

`Clock` — класс из JDK, повесить на него `@Component` нельзя. Поэтому создаём бин методом с `@Bean` внутри класса с `@Configuration`. Spring вызовет метод при старте и положит результат в контейнер.

### Шаг 7. Сервисы — главный код урока

![Читатель и книга — обе записи существуют → Доступность — проверить лимит и остаток → Выдача — срок 14 дней.](../illustrations/05-rest-api/shag-7-servisy-glavnyy-kod-uroka.svg)

⌨️ **Набери руками `LoanService`.** Здесь все правила библиотеки — это то, о чём тебя будут спрашивать по проекту ([готовый файл](code/src/main/java/dev/polka/service/LoanService.java)):

```java
@Service
public class LoanService {

    private static final Logger log = LoggerFactory.getLogger(LoanService.class);

    public static final int MAX_ACTIVE_LOANS = 3;
    public static final Duration LOAN_PERIOD = Duration.ofDays(14);

    private final LoanRepository loans;
    private final BookRepository books;
    private final UserRepository users;
    private final Clock clock;

    public LoanService(LoanRepository loans, BookRepository books, UserRepository users, Clock clock) {
        this.loans = loans;
        this.books = books;
        this.users = users;
        this.clock = clock;
    }

    @Transactional
    public Loan borrow(Long userId, Long bookId) {
        User user = findUser(userId);
        Book book = books.findById(bookId)
                .orElseThrow(() -> new NotFoundException("Книга с id " + bookId + " не найдена"));

        if (loans.existsByUserIdAndBookIdAndReturnedAtIsNull(userId, bookId)) {
            throw new BusinessRuleException("Эта книга уже у вас на руках");
        }
        if (loans.countByUserIdAndReturnedAtIsNull(userId) >= MAX_ACTIVE_LOANS) {
            throw new BusinessRuleException(
                    "На руках уже " + MAX_ACTIVE_LOANS + " книги — сначала верните одну");
        }
        if (loans.countByBookIdAndReturnedAtIsNull(bookId) >= book.getTotalCopies()) {
            throw new BusinessRuleException("Все экземпляры «" + book.getTitle() + "» сейчас на руках");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        Loan loan = loans.save(new Loan(user, book, now, now.plus(LOAN_PERIOD)));
        log.info("Выдача #{}: пользователь {} взял книгу {}, вернуть до {}",
                loan.getId(), userId, bookId, loan.getDueAt());
        return loan;
    }

    @Transactional
    public Loan returnBook(Long userId, Long loanId) {
        Loan loan = findLoanFor(userId, loanId);
        if (!loan.isActive()) {
            throw new BusinessRuleException("Эта книга уже возвращена");
        }
        loan.markReturned(LocalDateTime.now(clock)); // UPDATE выполнится сам при коммите
        log.info("Выдача #{}: книга {} возвращена (отметил пользователь {})",
                loanId, loan.getBook().getId(), userId);
        return loan;
    }

    @Transactional(readOnly = true)
    public Loan get(Long userId, Long loanId) {
        return findLoanFor(userId, loanId);
    }

    @Transactional(readOnly = true)
    public List<Loan> activeLoansOf(Long userId) {
        return loans.findActiveByUser(userId);
    }

    @Transactional(readOnly = true)
    public List<Loan> overdue() {
        return loans.findOverdue(LocalDateTime.now(clock));
    }

    // Смотреть и возвращать выдачу может только тот, кто взял книгу, или администратор
    private Loan findLoanFor(Long userId, Long loanId) {
        Loan loan = loans.findWithDetailsById(loanId)
                .orElseThrow(() -> new NotFoundException("Выдача с id " + loanId + " не найдена"));
        User user = findUser(userId);
        boolean isOwner = loan.getUser().getId().equals(userId);
        if (!isOwner && !user.isAdmin()) {
            throw new ForbiddenException("Это чужая выдача");
        }
        return loan;
    }

    private User findUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id " + userId + " не найден"));
    }
}
```

Что здесь происходит:

- **`borrow`** проверяет правила по очереди. Сначала находит читателя и книгу: нет — `NotFoundException`. Потом три правила, при нарушении любого — `BusinessRuleException`. Если всё хорошо, сохраняет выдачу со сроком «сейчас + 14 дней». Вся работа — в одной транзакции.
- **`orElseThrow(() -> new ...)`** — у `Optional` из репозитория: «дай значение, а если его нет — брось это исключение».
- **`returnBook`** не вызывает `save()`. Выдача загружена в этой транзакции (она managed), поэтому Hibernate сам заметит изменение `returnedAt` и сделает `UPDATE` при коммите. Это dirty checking из урока 04.
- **`findLoanFor`** — общая проверка «владелец или админ» для просмотра и возврата. Такие приватные методы-помощники убирают дублирование.
- Методы, которые только читают, помечены `readOnly = true`.

⌨️ **Набери руками `BookService`** ([готовый файл](code/src/main/java/dev/polka/service/BookService.java)). Самое интересное в нём — изменение и удаление:

```java
@Transactional
public Book update(Long id, String title, String author, Integer publishedYear, int totalCopies) {
    Book book = findBook(id);
    long onLoan = loans.countByBookIdAndReturnedAtIsNull(id);
    if (totalCopies < onLoan) {
        throw new BusinessRuleException(
                "Сейчас на руках " + onLoan + " экз. этой книги — нельзя оставить меньше");
    }
    book.update(title, author, publishedYear, totalCopies);
    return book; // save() не нужен: dirty checking
}

@Transactional
public void delete(Long id) {
    Book book = findBook(id);
    if (loans.countByBookIdAndReturnedAtIsNull(id) > 0) {
        throw new BusinessRuleException(
                "Книга «" + book.getTitle() + "» сейчас у читателя — удалить её нельзя");
    }
    // Сначала удаляем историю выдач: на книгу ссылается внешний ключ loans.book_id.
    // Оба удаления в одной транзакции: выполнятся либо оба, либо ни одного.
    loans.deleteAllByBookId(id);
    books.delete(book);
}
```

Метод `search` ограничивает страницу: `PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100))` — страница не меньше 0, размер от 1 до 100. `Math.clamp` появился в Java 21.

**Сверка рабочего дерева после шага 7** · ветка `lesson-05-rest-api`

```text
polka/
├── pom.xml                                              шаг 2
└── src/main/java/dev/polka/
    ├── domain/
    │   ├── Loan.java                                    шаг 3 · изменены
    │   └── Book.java                                    шаг 3 · изменены
    ├── repository/
    │   ├── LoanRepository.java                          шаг 4 · изменены
    │   └── BookRepository.java                          шаг 4 · изменены
    ├── service/
    │   ├── NotFoundException.java                       шаг 5
    │   ├── BusinessRuleException.java                   шаг 5
    │   ├── ForbiddenException.java                      шаг 5
    │   ├── LoanService.java                             шаг 7
    │   └── BookService.java                             шаг 7
    └── config/ClockConfig.java                          шаг 6
```

После шага 1 пакеты `hello/` и `playground/` удалены. `PolkaApplication.java`, сущности, репозитории и обе миграции остаются в проекте.

### Шаг 8. DTO

![BorrowRequest — номер книги. LoanResponse — сведения о выдаче. PageResponse — страница результата.](../illustrations/05-rest-api/shag-8-dto.svg)

Создай пакет `dev.polka.api.dto` ([готовые файлы](code/src/main/java/dev/polka/api/dto)).

⌨️ **Набери руками `BookRequest` и `BorrowRequest`** — на них тренируем аннотации валидации:

```java
public record BookRequest(

        @NotBlank(message = "Укажите название")
        @Size(max = 255, message = "Название не длиннее 255 символов")
        String title,

        @NotBlank(message = "Укажите автора")
        @Size(max = 255, message = "Имя автора не длиннее 255 символов")
        String author,

        @Min(value = 1, message = "Год должен быть положительным")
        @Max(value = 2100, message = "Год не может быть больше 2100")
        Integer publishedYear, // необязательное поле: может прийти null

        @NotNull(message = "Укажите количество экземпляров")
        @Min(value = 1, message = "Нужен хотя бы один экземпляр")
        @Max(value = 1000, message = "Не больше 1000 экземпляров")
        Integer totalCopies) {
}
```

```java
public record BorrowRequest(
        @NotNull(message = "Укажите id книги")
        Long bookId) {
}
```

📋 **Ответы можно скопировать:** `BookResponse`, `LoanResponse`, `PageResponse`. В каждом есть статический метод `from(...)`, который перекладывает данные из сущности или проекции в DTO.

### Шаг 9. Контроллеры

![POST /api/loans — запрос читателя → LoanService — создаёт выдачу → 201 Created — Location новой выдачи.](../illustrations/05-rest-api/shag-9-kontrollery.svg)

Создай пакет `dev.polka.api`. ⌨️ **Набери руками оба контроллера.** Это главные аннотации Spring MVC, их спрашивают.

`BookApiController` ([готовый файл](code/src/main/java/dev/polka/api/BookApiController.java)):

```java
@RestController
@RequestMapping("/api/books") // общий префикс для всех методов класса
public class BookApiController {

    private final BookService bookService;

    public BookApiController(BookService bookService) {
        this.bookService = bookService;
    }

    // GET /api/books?query=код&page=0&size=20
    @GetMapping
    public PageResponse<BookResponse> search(@RequestParam(defaultValue = "") String query,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(bookService.search(query, page, size).map(BookResponse::from));
    }

    // GET /api/books/5
    @GetMapping("/{id}")
    public BookResponse get(@PathVariable Long id) {
        return BookResponse.from(bookService.get(id));
    }

    // POST /api/books + JSON. Ответ: 201 Created и заголовок Location с адресом новой книги
    @PostMapping
    public ResponseEntity<BookResponse> create(@Valid @RequestBody BookRequest request) {
        Book book = bookService.create(
                request.title(), request.author(), request.publishedYear(), request.totalCopies());
        return ResponseEntity
                .created(URI.create("/api/books/" + book.getId()))
                .body(BookResponse.from(bookService.get(book.getId())));
    }

    // PUT /api/books/5 + JSON: заменить данные книги целиком
    @PutMapping("/{id}")
    public BookResponse update(@PathVariable Long id, @Valid @RequestBody BookRequest request) {
        bookService.update(
                id, request.title(), request.author(), request.publishedYear(), request.totalCopies());
        return BookResponse.from(bookService.get(id));
    }

    // DELETE /api/books/5. Ответ: 204 No Content — всё получилось, показывать нечего
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        bookService.delete(id);
    }
}
```

Новые аннотации:

- **`@RequestMapping("/api/books")`** на классе — общий префикс адресов. `@GetMapping("/{id}")` внутри означает `GET /api/books/{id}`.
- **`@PathVariable`** — взять значение из самого адреса: `/api/books/5` → `id = 5`.
- **`@RequestParam`** — взять параметр после `?`: `?query=код`.
- **`@RequestBody`** — взять тело запроса (JSON) и превратить его в объект `BookRequest`.
- **`@Valid`** — проверить этот объект по аннотациям валидации.
- **`ResponseEntity`** — ответ, у которого можно задать код и заголовки. `ResponseEntity.created(uri)` — это код 201 плюс заголовок `Location`.
- **`@ResponseStatus(HttpStatus.NO_CONTENT)`** — какой код вернуть, если метод ничего не возвращает.

`LoanApiController` ([готовый файл](code/src/main/java/dev/polka/api/LoanApiController.java)) устроен так же. Новое в нём — заглушка `@RequestHeader("X-User-Id") Long userId`: она берёт значение из заголовка запроса. Ещё одна деталь — метод `toResponse`, который превращает `Loan` в `LoanResponse` с текущим временем из `Clock`:

```java
// POST /api/loans  {"bookId": 5}  →  201 Created
@PostMapping
public ResponseEntity<LoanResponse> borrow(@RequestHeader(USER_HEADER) Long userId,
                                           @Valid @RequestBody BorrowRequest request) {
    Loan loan = loanService.borrow(userId, request.bookId());
    return ResponseEntity
            .created(URI.create("/api/loans/" + loan.getId()))
            .body(toResponse(loan));
}
```

### Шаг 10. Обработчик ошибок

![Лимит исчерпан — сервис бросает исключение → ApiErrorHandler — переводит в HTTP → 409 Conflict — клиент видит причину.](../illustrations/05-rest-api/shag-10-obrabotchik-oshibok.svg)

⌨️ **Набери руками `ApiErrorHandler`** — «как вы обрабатываете ошибки в REST API?» спрашивают постоянно ([готовый файл](code/src/main/java/dev/polka/api/ApiErrorHandler.java)):

```java
@RestControllerAdvice(basePackages = "dev.polka.api")
public class ApiErrorHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    // Не прошла проверка @Valid: дописываем в ответ, какие поля и почему
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        ProblemDetail problem = e.getBody(); // готовый ProblemDetail, который собрал Spring
        problem.setDetail("Некоторые поля заполнены неверно");
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : e.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        problem.setProperty("errors", errors);
        return handleExceptionInternal(e, problem, headers, status, request);
    }
}
```

Три метода с `@ExceptionHandler` превращают наши исключения в нужные коды. Четвёртый — `@Override` метода базового класса: ошибки валидации уже приходят в формате `ProblemDetail`, мы только дописываем в них словарь «поле → что не так».

### Шаг 11. Swagger

![OpenApiConfig — название и описание → Swagger UI — список операций → Try it out — проверка запроса.](../illustrations/05-rest-api/shag-11-swagger.svg)

📋 **Можно скопировать** `OpenApiConfig` ([готовый файл](code/src/main/java/dev/polka/config/OpenApiConfig.java)): там только заголовок и описание, которые покажет Swagger.

Запусти приложение и открой http://localhost:8080/swagger-ui.html. Ты увидишь все эндпоинты API, сгруппированные по контроллерам. Раскрой `GET /api/books` → **Try it out** → **Execute**: запрос уйдёт в твоё приложение, а ниже появится ответ.

### Шаг 12. Отчёт на JdbcClient

![Выдачи — сгруппировать по книге → JdbcClient — прочитать результат → Популярные книги — отчёт API.](../illustrations/05-rest-api/shag-12-otchet-na-jdbcclient.svg)

⌨️ **Набери руками** `PopularBook` и `ReportRepository` — это твой пример «работы с JDBC» для собеседования ([готовые файлы](code/src/main/java/dev/polka/repository)):

```java
// Строка отчёта. JdbcClient сам разложит колонки по полям: times_borrowed → timesBorrowed
public record PopularBook(Long id, String title, String author, long timesBorrowed) {
}
```

```java
@Repository
public class ReportRepository {

    private final JdbcClient jdbc; // Spring Boot создал его сам

    public ReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // Самые популярные книги за всё время — запрос №12 из урока 02
    public List<PopularBook> findPopularBooks(int limit) {
        return jdbc.sql("""
                        SELECT b.id, b.title, b.author, COUNT(l.id) AS times_borrowed
                        FROM books b
                        JOIN loans l ON l.book_id = b.id
                        GROUP BY b.id
                        ORDER BY times_borrowed DESC, b.title
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query(PopularBook.class)
                .list();
    }
}
```

📋 `ReportService` и `ReportApiController` (`GET /api/reports/popular-books?limit=3`) **можно скопировать**: они устроены так же, как остальные сервисы и контроллеры.

**Сверка рабочего дерева после шага 12** · ветка `lesson-05-rest-api`

```text
polka/
└── src/main/java/dev/polka/
    ├── api/
    │   ├── dto/
    │   │   ├── BookRequest.java                         шаг 8
    │   │   ├── BookResponse.java                        шаг 8
    │   │   ├── BorrowRequest.java                       шаг 8
    │   │   ├── LoanResponse.java                        шаг 8
    │   │   └── PageResponse.java                        шаг 8
    │   ├── BookApiController.java                       шаг 9
    │   ├── LoanApiController.java                       шаг 9
    │   ├── ApiErrorHandler.java                         шаг 10
    │   └── ReportApiController.java                     шаг 12
    ├── config/OpenApiConfig.java                        шаг 11
    ├── repository/
    │   ├── PopularBook.java                             шаг 12
    │   └── ReportRepository.java                        шаг 12
    └── service/ReportService.java                       шаг 12
```

На шаге 13 дополняется `BookService.java`. На шагах 14–15 проверяй ответы API и консоль. Коллекцию для Postman можно импортировать прямо из папки курса.

### Шаг 13. Логи в сервисах

![Создание — id новой книги. Изменение — id обновлённой книги. Удаление — id удалённой книги.](../illustrations/05-rest-api/shag-13-logi-v-servisakh.svg)

Логи в `LoanService` уже есть в коде шага 7. ⌨️ **Добавь руками** логи в `BookService`: при создании, изменении и удалении книги.

```java
private static final Logger log = LoggerFactory.getLogger(BookService.class);
...
log.info("Добавлена книга #{} «{}», экземпляров: {}", book.getId(), title, totalCopies);
```

Импорты — из пакета `org.slf4j`.

### Шаг 14. Пробуем API: Postman или curl

![Клиент — Postman или curl → Запрос — метод, путь и данные → Ответ — сверить статус и тело.](../illustrations/05-rest-api/shag-14-probuem-api-postman-ili-curl.svg)

Запусти приложение. Теперь проверим живыми запросами всё, что написали: каталог, правила выдачи, ошибки. Инструмент выбирай сама (теория, раздел 13):

- **Postman** — сначала сделай четыре запроса руками, чтобы освоиться, а потом импортируй готовую коллекцию: в ней все запросы этого шага по порядку и с автоматическими проверками;
- **curl** — команды для Git Bash даны ниже у каждой проверки.

Swagger держи открытым рядом: в нём удобно подсмотреть, какие поля ждёт эндпоинт.

> **Про данные.** Запросы меняют базу: создают книги, выдают и возвращают их. Ожидаемые ответы ниже рассчитаны на **свежую базу** и выполнение сверху вниз. Если ты уже что-то пробовала и ответы не сходятся, пересоздай базу: останови приложение → `docker compose down -v` → `docker compose up -d` → снова запусти приложение. Flyway заново создаст таблицы и тестовые данные. Без Docker: в pgAdmin удали базу `polka` и создай заново второй командой из `00-create-database.sql`.

#### Postman: четыре запроса руками

![Params — размер страницы и поиск. Body — поля новой книги. Headers — номер читателя.](../illustrations/05-rest-api/postman-chetyre-zaprosa-rukami.svg)

⌨️ Сделай их сама, без импорта. Это как набирать код руками: так запоминается, где что находится в Postman. Все четыре запроса ничего не меняют в базе. Сохраняй их в коллекцию «Полка» из урока 03 (`Ctrl+S`).

**1. Параметры в адресе.** **+** → метод `GET` → адрес `http://localhost:8080/api/books` → вкладка **Params** → *Key* `size`, *Value* `3` → **Send**. Статус `200 OK`, в **Body** — JSON, в `items` три книги. Postman показывает JSON в режиме **Pretty**: с отступами и подсветкой, так его легко читать.

**2. Поиск.** В этом же запросе сними галочку слева от `size` (параметр выключится, но не удалится) и добавь строку `query` = `код` → **Send**. Остались две книги со словом «код» в названии. Русские буквы в адресе Postman закодировал сам.

**3. JSON в теле запроса.** **+** → метод `POST` → адрес `http://localhost:8080/api/books` → вкладка **Body** → переключатель **raw** → в выпадающем списке справа выбери **JSON** (по умолчанию там *Text*). Вставь книгу с ошибками:

```json
{
  "title": "",
  "author": "Кто-то",
  "totalCopies": 0
}
```

→ **Send**. Статус `400 Bad Request`, в теле — `ProblemDetail` с ошибками по полям. Когда ты выбрала JSON, Postman сам добавил к запросу заголовок `Content-Type: application/json`. Он есть во вкладке **Headers** запроса среди автоматических заголовков — они скрыты, но их можно развернуть. Переключи список обратно на *Text* и отправь ещё раз: сервер ответит `415 Unsupported Media Type` — «не понимаю такой формат тела». Запомни эту ошибку, на неё все натыкаются. Верни **JSON**.

**4. Свой заголовок.** **+** → `GET` → `http://localhost:8080/api/loans/my` → **Send**. Ответ `400`: сервер не знает, чьи книги показать, и `detail` так и пишет: `Required header 'X-User-Id' is not present.` Открой вкладку **Headers**, добавь *Key* `X-User-Id`, *Value* `2` → **Send**. Теперь `200 OK` и книги Анны.

#### Postman: готовая коллекция

![Import — файл коллекции → Runner — запросы по очереди → Результаты — статусы и проверки.](../illustrations/05-rest-api/postman-gotovaya-kollektsiya.svg)

Остальные запросы набирать не нужно 📋: рядом с уроком лежит готовая коллекция — файл [`postman/polka-05-rest-api.postman_collection.json`](postman/polka-05-rest-api.postman_collection.json).

1. Если курса нет у тебя на компьютере, открой файл по ссылке на GitHub и нажми кнопку скачивания (*Download raw file*) справа над содержимым.
2. В Postman нажми **Import** (слева вверху), перетащи файл в окно и подтверди импорт.
3. Слева в **Collections** появится «Полка — урок 05 (REST API)» с четырьмя папками. Запросы в них идут в том же порядке, что и проверки ниже.

Прежде чем отправлять, посмотри, как коллекция устроена:

- Нажми на название коллекции → вкладка **Variables**. Там переменная `baseUrl` со значением `http://localhost:8080`. Все адреса в запросах начинаются с `{{baseUrl}}`, и Postman подставляет туда значение переменной.
- Открой любой запрос → вкладка **Scripts** → **Post-response** (в старых версиях Postman эта вкладка называлась **Tests**). Там проверки на JavaScript:

  ```javascript
  pm.test('201 Created', () => pm.response.to.have.status(201));
  ```

  Читается почти как текст: «проверка "201 Created": у ответа должен быть статус 201». Писать такие скрипты тебе не нужно, они уже готовы. После **Send** результат появится во вкладке ответа **Test Results**: зелёный *PASS* или красный *FAIL*.
- Запрос «Добавить книгу → 201» сохраняет id новой книги в переменную `newBookId`, а следующие запросы подставляют её в адрес: `{{baseUrl}}/api/books/{{newBookId}}`. Поэтому выполнять запросы нужно по порядку.

Проходи коллекцию сверху вниз: открыла запрос → **Send** → сверила ответ с описанием ниже → заглянула в **Test Results**.

Когда пройдёшь всё, запусти коллекцию целиком. Пересоздай базу (см. «Про данные» выше), затем правый клик по коллекции → **Run collection** → **Run**. Postman выполнит все запросы подряд и покажет итог: сколько проверок прошло. Так в командах быстро убеждаются, что после изменений в коде API работает как раньше. На бесплатном тарифе число таких запусков в месяц ограничено, но на курс хватит с запасом.

#### curl

![-X — метод запроса. -H — заголовок. -d — тело запроса.](../illustrations/05-rest-api/curl.svg)

Команды — для Git Bash. Если вместо русских букв приходят `????` или кракозябры, а запросы с русским текстом отвечают `400`, вернись в урок 00, шаг 6. Что значат флаги `-s`, `-i`, `-X`, `-H`, `-d`, смотри в таблице из раздела 13 теории.

#### Проверки

![Получить каталог — 200. Взять книгу — 201. Повторить выдачу той же книги — 409.](../illustrations/05-rest-api/proverki.svg)

У каждой проверки — команда curl и название того же запроса в коллекции Postman.

**Каталог: список и поиск.** Postman: «1. Каталог» → «Первые 3 книги» и «Поиск «код»».

```bash
curl -s "http://localhost:8080/api/books?size=3"
curl -s -G "http://localhost:8080/api/books" --data-urlencode "query=код"
```

Ответ на поиск:

```json
{"items":[{"id":2,"title":"Совершенный код","author":"Стив Макконнелл","publishedYear":2004,"totalCopies":1,"available":1},
          {"id":1,"title":"Чистый код","author":"Роберт Мартин","publishedYear":2008,"totalCopies":2,"available":0}],
 "page":0,"size":20,"totalItems":2,"totalPages":1}
```

**Одна книга и несуществующая книга.** Postman: «Одна книга: «Чистый код»» и «Несуществующая книга → 404».

```bash
curl -s http://localhost:8080/api/books/1
```

```json
{"id":1,"title":"Чистый код","author":"Роберт Мартин","publishedYear":2008,"totalCopies":2,"available":0}
```

Книга есть, но оба экземпляра на руках, поэтому `available` равно 0. А на несуществующую книгу сервер отвечает 404 в формате `ProblemDetail`:

```bash
curl -s -i http://localhost:8080/api/books/999
```

```
HTTP/1.1 404
Content-Type: application/problem+json

{"detail":"Книга с id 999 не найдена","instance":"/api/books/999","status":404,"title":"Not Found"}
```

**Создать книгу — 201 и заголовок `Location`.** Postman: «Добавить книгу → 201». Заголовок `Location` в Postman смотри во вкладке **Headers** ответа.

```bash
curl -s -i -X POST http://localhost:8080/api/books \
     -H "Content-Type: application/json" \
     -d '{"title":"Изучаем SQL","author":"Алан Бьюли","publishedYear":2007,"totalCopies":2}'
```

```
HTTP/1.1 201
Location: /api/books/11

{"id":11,"title":"Изучаем SQL","author":"Алан Бьюли","publishedYear":2007,"totalCopies":2,"available":2}
```

`-X POST` — метод, `-H` — заголовок (`Content-Type: application/json` говорит «в теле JSON»), `-d` — тело запроса.

**Неправильные данные — 400 со списком ошибок по полям.** Postman: «Добавить книгу с ошибками → 400».

```bash
curl -s -X POST http://localhost:8080/api/books \
     -H "Content-Type: application/json" -d '{"title":"","author":"Кто-то","totalCopies":0}'
```

```json
{"detail":"Некоторые поля заполнены неверно","instance":"/api/books","status":400,"title":"Bad Request",
 "errors":{"title":"Укажите название","totalCopies":"Нужен хотя бы один экземпляр"}}
```

**Изменить книгу — `PUT`.** Postman: «Изменить новую книгу → 200».

```bash
curl -s -X PUT http://localhost:8080/api/books/11 \
     -H "Content-Type: application/json" \
     -d '{"title":"Изучаем SQL","author":"Алан Бьюли","publishedYear":2021,"totalCopies":3}'
```

```json
{"id":11,"title":"Изучаем SQL","author":"Алан Бьюли","publishedYear":2021,"totalCopies":3,"available":3}
```

`PUT` заменяет книгу целиком, поэтому в теле все поля, даже те, что не менялись. Не передашь `publishedYear` — он станет пустым. В этом и разница между `PUT` и `PATCH` из теории.

**Выдача.** Анна (id 2) берёт «Паттерны» (id 5) — теперь у неё 3 книги. Postman: «2. Выдачи» → «Анна берёт «Паттерны» → 201».

```bash
curl -s -i -X POST http://localhost:8080/api/loans \
     -H "Content-Type: application/json" -H "X-User-Id: 2" -d '{"bookId":5}'
```

```
HTTP/1.1 201
Location: /api/loans/9

{"id":9,"bookId":5,"bookTitle":"Паттерны объектно-ориентированного проектирования","userId":2,"userName":"Анна",
 "borrowedAt":"2026-09-28T12:29:49.77","dueAt":"2026-10-12T12:29:49.77","returnedAt":null,"overdue":false}
```

**Правила выдачи.** Каждое должно вернуть **409** со своим текстом. Postman: три следующих запроса папки «2. Выдачи».

| Кто и что берёт | Ответ |
|---|---|
| Анна — четвёртую книгу («Преступление и наказание», id 9) | `На руках уже 3 книги — сначала верните одну` |
| Глеб (id 5) — «Чистый код» | `Все экземпляры «Чистый код» сейчас на руках` |
| Анна — «Чистый код» ещё раз | `Эта книга уже у вас на руках` |

```bash
curl -s -X POST http://localhost:8080/api/loans -H "Content-Type: application/json" -H "X-User-Id: 2" -d '{"bookId":9}'
curl -s -X POST http://localhost:8080/api/loans -H "Content-Type: application/json" -H "X-User-Id: 5" -d '{"bookId":1}'
curl -s -X POST http://localhost:8080/api/loans -H "Content-Type: application/json" -H "X-User-Id: 2" -d '{"bookId":1}'
```

**Мои книги, возврат и просрочки.** Postman: следующие запросы папки «2. Выдачи», от «Мои книги (Анна)» до «Просроченные выдачи».

```bash
curl -s http://localhost:8080/api/loans/my -H "X-User-Id: 2"                  # три книги, одна с "overdue":true
curl -s -i -X POST http://localhost:8080/api/loans/1/return -H "X-User-Id: 3" # Борис возвращает книгу Анны → 403 «Это чужая выдача»
curl -s -i -X POST http://localhost:8080/api/loans/1/return -H "X-User-Id: 2" # Анна возвращает свою → 200
curl -s -i -X POST http://localhost:8080/api/loans/1/return -H "X-User-Id: 2" # ещё раз → 409 «Эта книга уже возвращена»
curl -s -i -X POST http://localhost:8080/api/loans/2/return -H "X-User-Id: 1" # администратор возвращает за Анну → 200
curl -s http://localhost:8080/api/loans/overdue                                # остались просрочки Веры
```

**Удаление и отчёт.** Postman: папка «3. Удаление и отчёт».

```bash
curl -s -i -X DELETE http://localhost:8080/api/books/6    # «Рефакторинг» у Веры → 409
curl -s -i -X DELETE http://localhost:8080/api/books/11   # новая книга → 204
curl -s "http://localhost:8080/api/reports/popular-books?limit=3"
```

**Стандартные ошибки Spring — тоже в формате `ProblemDetail`.** Postman: папка «4. Неправильные запросы».

```bash
curl -s -X POST http://localhost:8080/api/loans -H "Content-Type: application/json" -d '{"bookId":1}'
curl -s -X POST http://localhost:8080/api/loans -H "Content-Type: application/json" -H "X-User-Id: 2" -d '{"bookId":'
curl -s http://localhost:8080/api/books/abc
```

| Что отправили | Ответ |
|---|---|
| Без заголовка `X-User-Id` | 400, `Required header 'X-User-Id' is not present.` |
| Оборванный JSON `{"bookId":` | 400, `Failed to read request` |
| `GET /api/books/abc` | 400, `Failed to convert 'id' with value: 'abc'` |

### Шаг 15. Смотрим логи

![Операция в API — создать выдачу → Консоль приложения — открыть лог → Запись INFO — сверить id.](../illustrations/05-rest-api/shag-15-smotrim-logi.svg)

Посмотри в консоль приложения. Среди строк Hibernate найдутся наши логи:

```
INFO ... dev.polka.service.LoanService : Выдача #9: пользователь 2 взял книгу 5, вернуть до 2026-10-12T12:29:49.77
INFO ... dev.polka.service.LoanService : Выдача #1: книга 1 возвращена (отметил пользователь 2)
INFO ... dev.polka.service.BookService : Добавлена книга #11 «Изучаем SQL», экземпляров: 2
```

По таким строкам потом восстанавливают, что происходило в системе.

---

## Проверь себя

![Каталог — поиск и страницы. Выдача — проверка правил. Ошибки — статус и ProblemDetail.](../illustrations/05-rest-api/prover-sebya.svg)

- [ ] Swagger открывается и показывает все эндпоинты.
- [ ] Ты прошла все проверки шага 14 в Postman или curl. Если в Postman — запуск коллекции целиком на свежей базе даёт все проверки зелёными.
- [ ] Создание книги возвращает 201 и `Location`, удаление — 204.
- [ ] Все три правила выдачи возвращают 409 со своими текстами, чужая выдача — 403.
- [ ] Неправильный JSON и пустые поля возвращают 400 в формате `ProblemDetail`.
- [ ] В логе видны строки о выдачах и возвратах.

## Сверься с готовым кодом

![Симптом — найти шаг урока → Папка code — открыть файл из этого шага → Сравнение — проверить разницу в поведении.](../illustrations/shared/sver-sya-s-gotovym-kodom.svg)

[code/](code/) — полностью рабочий проект урока. Сравнить со своим в IDEA: **Compare Directories** (`Ctrl+D`) для своей папки `src` и `05-rest-api/code/src`.

## Частые ошибки

![400 — проверь входные поля. 404 — проверь id. 409 — проверь состояние выдач.](../illustrations/05-rest-api/chastye-oshibki.svg)

| Симптом | Причина | Что делать |
|---|---|---|
| `415 Unsupported Media Type` | Сервер не понял, что в теле JSON: нет заголовка `Content-Type: application/json` | curl: добавь `-H "Content-Type: application/json"`. Postman: **Body** → **raw** → в списке справа **JSON**, а не *Text* |
| `LazyInitializationException` при формировании ответа | Выдача загружена без книги или читателя | Используй методы с `join fetch` (`findWithDetailsById`, `findActiveByUser`) |
| На любую ошибку приходит 500 | `ApiErrorHandler` не в пакете `dev.polka.api` или нет `@RestControllerAdvice` | Проверь пакет и аннотацию |
| Ошибки валидации без поля `errors` | Не переопределён `handleMethodArgumentNotValid` или не стоит `@Valid` | Сверь с шагами 9–10 |
| `404` на `/swagger-ui.html` | Нет зависимости springdoc или Maven не перезагружен | Шаг 2, затем **Maven → Reload project** |
| В запросе кириллица превращается в `????` или нечитаемые символы | Копия curl из Git Bash может исказить текст аргумента | В Git Bash подключи curl из Windows по инструкции в уроке 00, шаг 6. Повтори запрос и сверь имя в ответе. |
| curl: `400` на поиск по-русски | Русские буквы вписаны прямо в адрес | `-G --data-urlencode "query=код"` |
| `Cannot deserialize value of type Long from String "abc"` | В JSON вместо числа строка | Проверь тело запроса |
| Postman: *Could not send request… ECONNREFUSED* | Приложение не запущено или запущено на другом порту | Запусти приложение. Порт должен совпадать с переменной `baseUrl` коллекции |
| Postman: ответы похожи на правильные, но в **Test Results** красные *FAIL* | База не свежая или запросы выполнялись не по порядку | Пересоздай базу («Про данные» в шаге 14) и пройди коллекцию сверху вниз |
| Postman: запросы с `{{newBookId}}` в адресе падают | Переменная пустая: не выполнен запрос «Добавить книгу → 201», который её заполняет | Выполни сначала его |

## Сохрани работу

![Ветка урока — сохранить коммиты → Pull request — проверить и слить → Локальная main — забрать изменения.](../illustrations/shared/sokhrani-rabotu.svg)

```bash
git add .  # подготовить изменения в корне проекта и его подпапках
# Сохранить подготовленные правки в локальной истории с сообщением после -m.
git commit -m "REST API книг и выдач: сервисы с бизнес-правилами, DTO, валидация, ProblemDetail, Swagger, отчёт на JdbcClient"
git push -u origin lesson-05-rest-api  # отправить ветку на GitHub и связать её с удалённой веткой
```

Открой pull request и слей его в `main`. Запиши в `NOTES.md` про REST, `@Transactional`, валидацию и `ProblemDetail`.

## Как рассказать на собеседовании

![Правило — до трёх книг → LoanService — проверка до записи → API — 409 при превышении.](../illustrations/05-rest-api/kak-rasskazat-na-sobesedovanii.svg)

> «Приложение разделено на слои: контроллеры отвечают только за HTTP, вся бизнес-логика — в сервисах, работа с базой — в репозиториях. Правила библиотеки — лимит три книги, ограниченное число экземпляров, возврат только владельцем или администратором — написаны в `LoanService`, и каждая операция выполняется в транзакции через `@Transactional`. Для REST API использую DTO на record, входные данные проверяю через Bean Validation. Ошибки обрабатываются централизованно в `@RestControllerAdvice` и возвращаются в стандартном формате Problem Details с правильными кодами: 404, 409, 403, 400. API документировано в Swagger. Руками API проверяю в Postman: у меня коллекция запросов с проверками кодов ответов, после изменений прогоняю её целиком. Отчёты пишу на чистом SQL через `JdbcClient`.»

**В резюме:** REST API (Spring MVC), Bean Validation, обработка ошибок (RFC 9457 Problem Details), OpenAPI/Swagger, Postman, Spring JDBC (JdbcClient), SLF4J.

---

## Топ-10 вопросов с собеседований

![Ресурс — что меняем. Метод — какое действие. Статус — чем завершилось.](../illustrations/05-rest-api/top-10-voprosov-s-sobesedovaniy.svg)

<details><summary>1. Что такое REST? Какие у него принципы?</summary>

![GET /api/books — читать каталог. POST /api/loans — оформить выдачу.](../illustrations/05-rest-api/6-rest-kak-ustroeno-api.svg)

Стиль построения API поверх HTTP. Ресурсы имеют адреса (`/api/books/5`), действие задаётся HTTP-методом (GET, POST, PUT, DELETE), сервер не хранит состояние клиента между запросами (stateless), результат сообщается кодом статуса, данные обычно передаются в JSON.
</details>

<details><summary>2. Какие HTTP-методы бывают? Что такое идемпотентность? Чем PUT отличается от PATCH и POST?</summary>

![POST — создать выдачу. PUT — заменить состояние ресурса. PATCH — частично изменить.](../illustrations/05-rest-api/otvet-2-kakie-http-metody-byvayut-chto-takoe-idempotentnost-chem-put-otlic.svg)

GET — получить, POST — создать, PUT — заменить целиком, PATCH — изменить частично, DELETE — удалить. Идемпотентный метод при повторе даёт тот же результат: GET, PUT, DELETE — да, POST — нет (два POST создадут два ресурса). PUT заменяет ресурс целиком по известному адресу, POST создаёт новый ресурс, адрес которого назначает сервер.
</details>

<details><summary>3. Какие коды ответов ты используешь и когда?</summary>

![201 — ресурс создан. 404 — ресурс не найден. 409 — конфликт с текущим состоянием.](../illustrations/05-rest-api/7-kody-otvetov-kakoy-kogda.svg)

200 — успех с данными, 201 — создано (+ заголовок Location), 204 — успех без тела, 400 — неправильный запрос (валидация, кривой JSON), 401 — не аутентифицирован, 403 — нет прав, 404 — не найдено, 409 — конфликт с текущим состоянием (все экземпляры на руках), 500 — ошибка сервера. 4xx — ошибка клиента, 5xx — ошибка сервера.
</details>

<details><summary>4. Зачем делить приложение на контроллеры, сервисы и репозитории?</summary>

![Контроллер — разбирает запрос → Сервис — проверяет условия → Репозиторий — читает и пишет.](../illustrations/05-rest-api/1-sloi-prilozheniya-kto-za-chto-otvechaet.svg)

Каждый слой отвечает за своё: контроллер — за HTTP, сервис — за бизнес-правила, репозиторий — за доступ к данным. Правило пишется в одном месте и переиспользуется (API и веб-страницы вызывают один сервис), логику можно тестировать без HTTP и базы, код проще читать и менять.
</details>

<details><summary>5. Что делает @Transactional? Когда он не работает?</summary>

![Вызов через прокси — начать транзакцию → Сервис — проверки и запись → Завершение — commit либо rollback.](../illustrations/05-rest-api/4-transactional-chto-delaet-i-gde-podvodnye-kamni.svg)

Spring оборачивает бин в прокси, который открывает транзакцию перед методом и коммитит после, а при исключении откатывает. По умолчанию откат только при RuntimeException и Error. Не работает при вызове метода изнутри того же класса (self-invocation — вызов идёт мимо прокси), на private-методах и если бин создан не Spring'ом. `readOnly = true` — транзакция только для чтения.
</details>

<details><summary>6. Зачем нужны DTO? Почему не возвращать сущности из контроллера?</summary>

![Сущность Loan — связи и состояние → LoanResponse — поля для клиента → JSON — публичный формат.](../illustrations/05-rest-api/8-dto-pochemu-naruzhu-ne-otdayut-sushchnosti.svg)

Сущность может содержать лишнее (хэш пароля), её ленивые связи ломают сериализацию в JSON (LazyInitializationException, прокси Hibernate), а API оказывается жёстко привязан к структуре базы. DTO — отдельный контракт API: клиент видит только то, что мы решили показать.
</details>

<details><summary>7. Как проверять входные данные в Spring?</summary>

![JSON — данные книги → @Valid — проверка полей → Ошибка ввода — 400 с описанием.](../illustrations/05-rest-api/9-validatsiya-vkhodnykh-dannykh.svg)

Bean Validation: аннотации `@NotNull`, `@NotBlank`, `@Size`, `@Min`, `@Max`, `@Email`, `@Pattern` на полях DTO и `@Valid` перед параметром контроллера. При нарушении Spring бросает `MethodArgumentNotValidException` и не вызывает метод; его перехватывают и возвращают 400 со списком ошибок по полям.
</details>

<details><summary>8. Как обрабатывать ошибки в REST API на Spring?</summary>

![Исключение — NotFoundException → ApiErrorHandler — назначает статус → ProblemDetail — описание ошибки.](../illustrations/05-rest-api/10-obrabotka-oshibok-odin-format-na-vse-api.svg)

Централизованно: класс с `@RestControllerAdvice`, в нём методы `@ExceptionHandler` для каждого типа исключения, которые возвращают нужный код и тело. Удобно наследоваться от `ResponseEntityExceptionHandler`, чтобы стандартные ошибки Spring тоже шли в одном формате. Формат ответа — `ProblemDetail` (RFC 9457).
</details>

<details><summary>9. Чем REST отличается от SOAP?</summary>

![REST — ресурсы и методы HTTP. SOAP — сообщение в XML-конверте.](../illustrations/05-rest-api/16-rest-ili-soap.svg)

SOAP — протокол с XML-сообщениями строгой структуры (Envelope/Body) и обязательным контрактом WSDL, много стандартов вокруг (безопасность, транзакции); в Java — JAX-WS. REST — архитектурный стиль поверх HTTP, обычно JSON, контракт необязателен (OpenAPI по желанию), проще и легче. SOAP встречается в банковских и корпоративных интеграциях, REST — почти во всех новых системах.
</details>

<details><summary>10. Как ты логируешь? Какие есть уровни логирования?</summary>

![TRACE и DEBUG — детали разработки. INFO — события приложения. WARN и ERROR — проблемы.](../illustrations/05-rest-api/otvet-10-kak-ty-logiruesh-kakie-est-urovni-logirovaniya.svg)

Через SLF4J (интерфейс), под ним Logback. Уровни: TRACE, DEBUG, INFO, WARN, ERROR. Пишу параметризованные сообщения (`log.info("Выдача #{}", id)`), а не склейку строк. INFO — важные бизнес-события, ERROR — ошибки для разбора. Уровни настраиваются по пакетам в `application.yml`. В логи нельзя писать пароли, токены и персональные данные.
</details>

---

Дальше: [Урок 06. Тесты](../06-tests/LESSON.md)
