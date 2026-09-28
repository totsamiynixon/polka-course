# Полка — сервис общей библиотеки

[![build](https://github.com/ТВОЁ-ИМЯ/polka/actions/workflows/build.yml/badge.svg)](https://github.com/ТВОЁ-ИМЯ/polka/actions/workflows/build.yml)

Учебный проект на Java и Spring Boot. «Полка» — сервис для общей библиотеки команды или общежития:
читатели смотрят каталог, берут книги на 14 дней и возвращают их, администратор ведёт каталог и видит,
кто просрочил возврат. У сервиса есть веб-страницы и REST API, которые работают на одной бизнес-логике.

![Каталог](docs/screenshots/catalog.png)

## Возможности

- Каталог с поиском и постраничным выводом: видно, сколько экземпляров свободно прямо сейчас
- Правила выдачи: не больше 3 книг на руках, ограниченное число экземпляров, одну книгу нельзя взять дважды, срок — 14 дней
- Возврат книги (читателем или администратором) и список просроченных выдач для администратора
- Регистрация и вход: форма входа для страниц, HTTP Basic для API, роли `USER` и `ADMIN`
- REST API с документацией Swagger и единым форматом ошибок (Problem Details, RFC 9457)
- Отчёт «популярные книги» на чистом SQL через `JdbcClient`

## Технологии

Java 21 · Spring Boot 4 (Web MVC, Data JPA, Security, Validation, Actuator) · Hibernate · PostgreSQL 17 ·
JDBC · Flyway · Thymeleaf · Swagger (springdoc-openapi) · JUnit · Mockito · AssertJ ·
Testcontainers · Maven · Docker · Git · GitHub Actions

## Как запустить

Нужен только Docker — приложение и база поднимаются одной командой:

```bash
git clone https://github.com/ТВОЁ-ИМЯ/polka.git
cd polka
docker compose up --build
```

Открой http://localhost:8080 и войди под тестовым пользователем:

| Email             | Пароль     | Роль  |
|-------------------|------------|-------|
| `admin@polka.dev` | `password` | ADMIN |
| `anna@polka.dev`  | `password` | USER  |
| `boris@polka.dev` | `password` | USER  |

Проверить, что приложение живо: http://localhost:8080/actuator/health

## Разработка

```bash
docker compose up -d db     # запустить только PostgreSQL
./mvnw spring-boot:run      # запустить приложение (или PolkaApplication из IDEA)
./mvnw verify               # все тесты; нужен Docker — тесты поднимают PostgreSQL через Testcontainers
```

## REST API

Документация и «песочница» для запросов: http://localhost:8080/swagger-ui.html

| Метод  | Адрес                           | Кому доступно       | Что делает                          |
|--------|---------------------------------|---------------------|-------------------------------------|
| POST   | `/api/auth/register`            | всем                | Регистрация                         |
| GET    | `/api/auth/me`                  | вошедшим            | Текущий пользователь                |
| GET    | `/api/books?query=&page=&size=` | всем                | Поиск по каталогу                   |
| GET    | `/api/books/{id}`               | всем                | Книга и число свободных экземпляров |
| POST   | `/api/books`                    | ADMIN               | Добавить книгу                      |
| PUT    | `/api/books/{id}`               | ADMIN               | Изменить книгу                      |
| DELETE | `/api/books/{id}`               | ADMIN               | Удалить книгу (если она не на руках)|
| POST   | `/api/loans`                    | вошедшим            | Взять книгу: `{"bookId": 5}`        |
| GET    | `/api/loans/my`                 | вошедшим            | Мои книги на руках                  |
| GET    | `/api/loans/{id}`               | владельцу или ADMIN | Одна выдача                         |
| POST   | `/api/loans/{id}/return`        | владельцу или ADMIN | Вернуть книгу                       |
| GET    | `/api/loans/overdue`            | ADMIN               | Просроченные выдачи                 |
| GET    | `/api/reports/popular-books`    | вошедшим            | Самые популярные книги              |

Пример запроса:

```bash
curl -u anna@polka.dev:password -H "Content-Type: application/json" \
     -d '{"bookId": 9}' http://localhost:8080/api/loans
```

Готовые запросы для Postman — [postman/polka.postman_collection.json](postman/polka.postman_collection.json).
Импортируй файл в Postman (**Import**) и выполняй запросы по порядку или запусти коллекцию целиком
(**Run collection**). Логин и пароль заданы на уровне папок, в каждом запросе есть проверка кода ответа.

## Как устроен проект

```
src/main/java/dev/polka
├── api          REST-контроллеры, DTO, обработчик ошибок (JSON)
├── web          MVC-контроллеры и формы (HTML-страницы)
├── service      бизнес-правила: выдача, возврат, каталог, регистрация
├── repository   репозитории Spring Data JPA и отчёт на JdbcClient
├── domain       сущности JPA: User, Book, Loan
├── security     пользователи для Spring Security
└── config       настройки безопасности, часов и Swagger
src/main/resources
├── db/migration миграции Flyway: схема и тестовые данные
└── templates    страницы Thymeleaf
Dockerfile         сборка образа приложения в два этапа
docker-compose.yml база данных и приложение вместе
postman/           коллекция запросов для Postman
```

## Архитектурные решения

- **Бизнес-правила живут в сервисах.** Веб-страницы и REST API вызывают одни и те же сервисы,
  поэтому каждое правило написано один раз.
- **Схемой БД управляет Flyway**, Hibernate только сверяет её с сущностями (`ddl-auto: validate`).
- **Связанные данные загружаются явно** через `join fetch` — без проблемы N+1; `open-in-view` выключен.
- **Две цепочки безопасности:** форма входа и сессия для страниц, HTTP Basic без сессий для API.
- **Текущее время берётся из `Clock`**, поэтому правила со сроками легко проверять в тестах.
- **Тесты работают с настоящим PostgreSQL** в Docker (Testcontainers), а не со встроенной базой.
- **Образ собирается в два этапа:** в итоговом образе только JRE и готовый jar, приложение работает не от root.

## Что можно улучшить

- [ ] Защитить выдачу последнего экземпляра от одновременных запросов (блокировка строки)
- [ ] JWT-токены для API вместо HTTP Basic
- [ ] Жанры книг (связь «многие ко многим») и фильтр по жанру
- [ ] Ежедневная задача по расписанию, которая находит просрочки
- [ ] Выложить сервис на облачный сервер
