# Урок 07. Spring Security: вход и роли

![Кто вошёл и что ему разрешено. Spring Security проверяет личность до вызова контроллера.](../illustrations/07-security/cover.svg)

> **Зачем для собеседования:** «чем аутентификация отличается от авторизации», «как хранить пароли», «чем 401 отличается от 403», «что такое JWT и сессия» — стандартные вопросы. Spring Security встречается почти во всех вакансиях на Spring.
> **Время:** около 4 часов.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

![Регистрация — создать читателя → Вход — подтвердить личность → Доступ — применить правила роли.](../illustrations/07-security/chto-sdelaem.svg)

- Закроем дыру с заголовком `X-User-Id`: теперь API будет пускать только по логину и паролю.
- Разберёмся, как правильно хранить пароли, и сохраним их в базе в виде BCrypt-хэшей.
- Настроим Spring Security: кому что можно (роли `USER` и `ADMIN`).
- Добавим регистрацию читателей.
- Научим Swagger отправлять логин и пароль.
- Проверим вход и права живыми запросами в Postman или curl — на выбор.
- Обновим тесты: проверим, что без входа — 401, а без прав — 403.

---

## Часть 1. Теория

![Учётные данные — передаёт клиент → Аутентификация — найти пользователя → Авторизация — разрешить действие.](../illustrations/07-security/chast-1-teoriya.svg)

> Около 50 минут чтения.

### 1. Где дыра в нашем API

![Номер от клиента — личность не подтверждена. Principal сервера — результат проверки входа.](../illustrations/07-security/1-gde-dyra-v-nashem-api.svg)

В уроке 05 клиент сам сообщал, кто он, в заголовке `X-User-Id`. Проверь, насколько это плохо. Запусти приложение (пока оно такое же, как после урока 06) и представься администратором: его id — 1.

```bash
curl -s -i -X POST http://localhost:8080/api/loans/7/return -H "X-User-Id: 1"
```

В Postman: метод `POST`, адрес `http://localhost:8080/api/loans/7/return`, во вкладке **Headers** — `X-User-Id` = `1`.

Сервер ответит `200 OK`: книгу, которая сейчас у Веры, «вернул» случайный человек. Он просто написал в заголовке чужой id. Так же можно брать книги от чужого имени и смотреть чужие выдачи. А список должников `GET /api/loans/overdue` вообще открыт всем — там даже заголовок не нужен. Сервер **верит клиенту на слово**, а проверить, что это правда, не может.

Нужно, чтобы клиент **доказал**, кто он. Проще всего — паролем, который знает только он.

### 2. Аутентификация и авторизация

![Кто это? — аутентификация → Что разрешено? — авторизация → Контроллер — выполняет запрос.](../illustrations/07-security/2-autentifikatsiya-i-avtorizatsiya.svg)

Два похожих слова, которые постоянно путают. На собеседовании спрашивают почти всегда.

- **Аутентификация** (authentication) — «**кто ты?**». Проверка, что пользователь — действительно тот, за кого себя выдаёт. Вход по логину и паролю — это аутентификация.
- **Авторизация** (authorization) — «**что тебе можно?**». Проверка прав уже известного пользователя: читатель может брать книги, администратор ещё и менять каталог.

Аналогия с офисом: на входе охранник смотрит паспорт и сверяет с фото — это аутентификация. Дальше твой пропуск открывает двери только твоего этажа — это авторизация.

Отсюда два разных кода ответа:

| Код | Что значит | Пример |
|---|---|---|
| **401 Unauthorized** | Не прошёл **аутентификацию**: не представился или неверный пароль | Запрос без логина и пароля |
| **403 Forbidden** | Аутентификацию прошёл, но **прав нет** | Анна (USER) просит список должников |

Название `401 Unauthorized` историческое и сбивает с толку: по смыслу это «не аутентифицирован».

### 3. Как хранить пароли

![Пароль при регистрации — ввод читателя → BCrypt — соль и хэширование → База — только хэш пароля.](../illustrations/07-security/3-kak-khranit-paroli.svg)

Пароли нужно сохранить в таблице `users`, чтобы при входе сравнить с введённым. Как их хранить?

**Вариант 1: как есть** (`password = 'password'`). Самый плохой вариант. Базу украли — злоумышленник получил все пароли. А люди используют один пароль везде: к почте, к банку.

**Вариант 2: хэш.** **Хэш-функция** превращает любую строку в «отпечаток» фиксированной длины. Главное свойство: по отпечатку нельзя восстановить исходную строку, а одна и та же строка всегда даёт один и тот же отпечаток. Храним отпечаток, а при входе считаем отпечаток введённого пароля и сравниваем. Пароля в базе нет.

Но есть две проблемы:

- **Одинаковые пароли дают одинаковые хэши.** Злоумышленник заранее считает хэши миллионов популярных паролей (такие таблицы называются радужными), ищет совпадения в украденной базе — и находит пароли.
- **Быстрые хэш-функции** (MD5, SHA-256) считаются за наносекунды. Видеокарта перебирает миллиарды вариантов в секунду.

**Вариант 3: медленный хэш с солью — правильный.** Используют специальные функции для паролей: **BCrypt**, Argon2, scrypt.

- **Соль** — случайная строка, которую добавляют к паролю перед хэшированием. У каждого пользователя своя соль, поэтому одинаковые пароли дают разные хэши, и заранее посчитанные таблицы бесполезны. Соль хранится прямо в строке хэша.
- **Медленность** — BCrypt специально сделан «тяжёлым»: один хэш считается десятки миллисекунд. Пользователь при входе этого не заметит, а перебор миллиардов вариантов станет невозможным.

Так выглядит BCrypt-хэш пароля `password`:

```
$2a$10$m9mQy7/JNWNlvBtDJk7egulqFSlmp4kUEjxXqFH0D2ZERb7vZQ4X6
 │   │  └── 22 символа соли, затем 31 символ самого хэша
 │   └───── «стоимость» 10: 2^10 = 1024 раунда хэширования
 └───────── версия алгоритма BCrypt
```

Если захэшировать тот же `password` ещё раз, получится **другая** строка, потому что будет другая соль. Как же тогда проверить пароль при входе? BCrypt достаёт соль из сохранённого хэша, хэширует введённый пароль с этой же солью и сравнивает результаты. В практике ты увидишь это своими глазами.

И ещё: **хэширование — не шифрование.** Зашифрованное можно расшифровать, если знать ключ. Хэш «расшифровать» нельзя в принципе. Для паролей нужно именно хэширование.

### 4. Как устроен Spring Security

![HTTP-запрос — вход в приложение → Цепочка фильтров — проверки безопасности → Контроллер — разрешённый запрос.](../illustrations/07-security/4-kak-ustroen-spring-security.svg)

Spring Security встаёт **перед** нашими контроллерами в виде цепочки **фильтров**. Фильтр — объект, который получает запрос раньше контроллера и может его пропустить дальше, изменить или сразу ответить сам.

```
запрос ─▶ [фильтр: достать логин и пароль] ─▶ [фильтр: кто ты? проверить пароль]
       ─▶ [фильтр: можно ли тебе сюда?] ─▶ DispatcherServlet ─▶ наш контроллер
                         │
                         └─ нельзя → сразу ответ 401 или 403, до контроллера запрос не дойдёт
```

Поэтому в контроллерах нет ни одной проверки прав: запрос без пароля до них просто не доходит.

Что происходит при запросе с логином и паролем, по шагам:

1. Фильтр достаёт из запроса email и пароль.
2. Spring Security вызывает наш **`UserDetailsService`**: «дай пользователя с таким логином». Мы ищем его в таблице `users`.
3. Мы возвращаем объект **`UserDetails`**: логин, хэш пароля и список прав (ролей).
4. **`PasswordEncoder`** (у нас BCrypt) сравнивает введённый пароль с хэшем.
5. Совпало — пользователь считается аутентифицированным. Spring кладёт его в **`SecurityContext`** — «карман», откуда его можно достать до конца обработки запроса.
6. Следующий фильтр проверяет права: пускать ли этого пользователя на этот адрес.
7. Если всё можно — запрос доходит до контроллера. Контроллер получает пользователя параметром с аннотацией **`@AuthenticationPrincipal`**.

Нам нужно написать только три вещи: как найти пользователя (`UserDetailsService`), как хэшировать пароли (`PasswordEncoder`) и правила доступа (`SecurityFilterChain`). Всё остальное Spring Security делает сам.

### 5. HTTP Basic: логин и пароль в каждом запросе

![Клиент — заголовок Authorization → Сервер — проверка логина и пароля → Следующий запрос — учётные данные снова.](../illustrations/07-security/5-http-basic-login-i-parol-v-kazhdom-zaprose.svg)

Как клиенту передать логин и пароль? Для API самый простой способ — **HTTP Basic**. Клиент добавляет к **каждому** запросу заголовок:

```
Authorization: Basic YW5uYUBwb2xrYS5kZXY6cGFzc3dvcmQ=
```

Непонятная строка — это `anna@polka.dev:password`, закодированная в **Base64**. Base64 — не шифрование, а просто способ записать текст «безопасными» символами: раскодировать его может кто угодно. Поэтому HTTP Basic допустим **только поверх HTTPS**: там весь трафик шифруется. У нас локальная разработка, поэтому пока работаем по HTTP.

Сервер при каждом запросе заново проверяет пароль. Никакой «сессии» он не хранит — это **stateless**, как и положено REST.

Собирать этот заголовок руками не нужно. `curl` делает это сам: `curl -u anna@polka.dev:password ...` добавит нужный заголовок. В Postman — вкладка **Authorization** → тип **Basic Auth** → два поля, *Username* и *Password*.

### 6. Сессии и токены: какие ещё бывают способы входа

![Сессия — сервер хранит состояние входа. JWT — сервер проверяет подпись и срок.](../illustrations/07-security/6-sessii-i-tokeny-kakie-eshche-byvayut-sposoby-vkhoda.svg)

HTTP Basic отправляет пароль в каждом запросе и каждый раз его проверяет. Это просто, но не всегда удобно. Есть ещё два популярных способа, их надо знать хотя бы на словах:

- **Сессия.** Пользователь один раз вводит логин и пароль на странице входа. Сервер запоминает его у себя и выдаёт браузеру **cookie** с номером сессии (`JSESSIONID`). Дальше браузер сам отправляет эту cookie с каждым запросом, а сервер по номеру понимает, кто пришёл. Так работают сайты с формой входа — в уроке 08 мы сделаем так для веб-страниц.
- **Токен (JWT).** После входа сервер выдаёт клиенту **подписанный токен** — строку, внутри которой записано «это Анна, роль USER, действует до 12:00». Клиент отправляет токен в заголовке `Authorization: Bearer ...`. Сервер ничего не хранит: он только проверяет подпись токена. Популярно для мобильных приложений и микросервисов.

| | Сессия | JWT |
|---|---|---|
| Где хранится состояние | На сервере | Внутри токена у клиента |
| Как передаётся | Cookie, браузер отправляет сам | Заголовок `Authorization: Bearer` |
| Выйти (отозвать доступ) | Легко: удалить сессию на сервере | Сложно: токен действует до конца срока |

В «Полке» для API используем HTTP Basic (просто и понятно), а переход на JWT — отличный следующий шаг для развития проекта.

### 7. CSRF — атака, о которой спросят

![Форма — получает CSRF-токен → Отправка — токен вместе с данными → Сервер — сверяет токен.](../illustrations/07-security/7-csrf-ataka-o-kotoroy-sprosyat.svg)

**CSRF** (Cross-Site Request Forgery, подделка межсайтового запроса) — атака на сайты с сессиями в cookie. Сценарий:

1. Анна вошла в «Полку», у неё в браузере cookie сессии.
2. Анна заходит на чужой сайт злоумышленника. На нём спрятана форма, которая сама отправляется на `http://polka.dev/api/books/1` с методом DELETE.
3. Браузер **сам прикладывает cookie** «Полки» к этому запросу — так браузеры работают со всеми запросами на сайт.
4. Сервер видит правильную сессию и думает, что запрос отправила сама Анна.

**Защита** — CSRF-токен: секретная случайная строка, которую сервер вставляет в каждую свою форму. Запрос без правильного токена отклоняется. Чужой сайт токен не знает, поэтому подделать запрос не может.

**Почему в нашем API защита от CSRF выключена?** Атака работает только потому, что браузер сам прикладывает cookie. У нашего API нет сессий и cookie: логин и пароль клиент передаёт в каждом запросе явно, и браузер сам их к чужому запросу не добавит. Для stateless API CSRF-защиту обычно отключают. А вот для веб-страниц с сессией в уроке 08 она будет **включена**.

### 8. Роли и правила доступа

![Гость — читать каталог. USER — свои выдачи. ADMIN — управление книгами.](../illustrations/07-security/8-roli-i-pravila-dostupa.svg)

У каждого пользователя «Полки» есть роль — `USER` или `ADMIN`. В Spring Security права называются **authorities**, а **роль** — это право с приставкой `ROLE_`: роль `ADMIN` = право `ROLE_ADMIN`. Когда в правилах доступа пишешь `hasRole("ADMIN")`, Spring ищет у пользователя право `ROLE_ADMIN`. Если вернёшь из `UserDetails` право без приставки, правило не сработает. Это частая ошибка.

Правила доступа описываются так:

```java
.authorizeHttpRequests(auth -> auth
        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()     // регистрация — всем
        .requestMatchers(HttpMethod.GET, "/api/books/**").permitAll()           // смотреть каталог — всем
        .requestMatchers("/api/books/**", "/api/loans/overdue").hasRole("ADMIN") // менять каталог — только админу
        .anyRequest().authenticated())                                         // остальное — любому вошедшему
```

**Правила проверяются сверху вниз, и срабатывает первое подходящее.** Поэтому порядок важен: сначала частные правила, в конце — общее `anyRequest()`. Если поставить `hasRole("ADMIN")` для `/api/books/**` выше строки про `GET`, то смотреть каталог тоже сможет только администратор.

`/**` означает «этот адрес и всё, что глубже»: `/api/books/**` подходит и к `/api/books`, и к `/api/books/5`.

Кроме адресов, права можно проверять прямо на методах: `@PreAuthorize("hasRole('ADMIN')")`. Но некоторые правила зависят от данных: «вернуть выдачу может её владелец или админ». Такое правило удобнее проверять в сервисе. Оно у нас уже есть с урока 05: `ForbiddenException`.

### 9. @AuthenticationPrincipal: кто сейчас работает с API

![Spring Security — проверил вход → CurrentUser — id и роль → Контроллер — получает principal.](../illustrations/07-security/9-authenticationprincipal-kto-seychas-rabotaet-s-api.svg)

После успешной аутентификации контроллер может получить текущего пользователя параметром:

```java
@PostMapping
public ResponseEntity<LoanResponse> borrow(@AuthenticationPrincipal CurrentUser me, ...) {
    Loan loan = loanService.borrow(me.getId(), request.bookId());
```

`me` — это тот самый объект `UserDetails`, который наш `UserDetailsService` вернул при проверке пароля. Подделать его, как заголовок `X-User-Id`, невозможно: он появляется только после проверки пароля.

---

## Часть 2. Практика

![Пользователь — добавить хэш пароля → Фильтры — задать правила → Тесты — проверить 401 и 403.](../illustrations/07-security/chast-2-praktika.svg)

### Шаг 0. Ветка под урок

![main — перейти в основную ветку → git pull — забрать изменения → lesson-07-security — создать ветку урока.](../illustrations/07-security/shag-0-vetka-pod-urok.svg)

```bash
git switch main && git pull  # перейти на main и при успехе забрать изменения с GitHub
git switch -c lesson-07-security  # создать от main ветку этого урока и перейти в неё
```

### Шаг 1. Подключаем Spring Security и смотрим, что будет

![Стартер Security — фильтры по умолчанию → Защищённый API — 401 без входа → Тестовый вход — пользователь из лога.](../illustrations/07-security/shag-1-podklyuchaem-spring-security-i-smotrim-chto-budet.svg)

📋 **Можно скопировать** в `pom.xml` ([готовый pom](code/pom.xml)):

```xml
<!-- Spring Security: вход, роли, хэширование паролей -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
```

И в тестовые зависимости:

```xml
<!-- Тестовые помощники Spring Security: запрос «от имени» пользователя -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security-test</artifactId>
    <scope>test</scope>
</dependency>
```

Перезагрузи Maven и **запусти приложение, ничего больше не меняя.** В логе появится:

```
Using generated security password: c5b7e9eb-6614-4951-88a2-1b21eb69a3c8

This generated password is for development use only. Your security configuration must be updated
before running your application in production.
```

Попробуй получить каталог.

**curl.** Флаги `-o /dev/null -w "%{http_code}\n"` означают «тело не показывай, выведи только код ответа»:

```bash
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/api/books                    # 401
curl -s -o /dev/null -w "%{http_code}\n" -u user:ПАРОЛЬ-ИЗ-ЛОГА "http://localhost:8080/api/books"   # 200
```

**Postman.** Отправь `GET http://localhost:8080/api/books` — получишь `401 Unauthorized`. Теперь открой вкладку **Authorization** → в списке *Auth Type* выбери **Basic Auth** → *Username* `user`, *Password* — пароль из лога → **Send**. Ответ `200 OK` и каталог.

А если открыть http://localhost:8080/api/books в браузере, он перебросит на стандартную страницу входа Spring Security.

Это принцип **«безопасно по умолчанию»** (secure by default): стоит подключить Spring Security, и он сразу закрывает **всё** приложение. Пускает только временного пользователя `user` с паролем из лога. Дальше мы объясним ему, откуда брать настоящих пользователей и кого куда пускать.

### Шаг 2. Пароли для тестовых пользователей

![V3__set_passwords.sql — миграция учётных записей → users.password — BCrypt-хэш → matches — проверка при входе.](../illustrations/07-security/shag-2-paroli-dlya-testovykh-pol-zovateley.svg)

Сейчас у пользователей в базе в поле `password` лежит заглушка `not-set`. Нужно положить туда BCrypt-хэши.

Сначала посмотрим, как хэш получается. Создай в `src/test/java/dev/polka` временный класс:

```java
public class HashGenerator {
    public static void main(String[] args) {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        System.out.println(encoder.encode("password"));
        System.out.println(encoder.encode("password"));   // тот же пароль ещё раз
    }
}
```

Запусти его (▶ у метода `main`). Получится что-то вроде:

```
$2a$10$m9mQy7/JNWNlvBtDJk7egulqFSlmp4kUEjxXqFH0D2ZERb7vZQ4X6
$2a$10$4lG9BmCEm1qG1JQkBxWo6uFVpkzmkQkHpD1ul6wg6CDP.bfth/Rj6
```

Один и тот же пароль — два **разных** хэша: у каждого своя соль. Удали этот класс, он больше не нужен.

Теперь миграция. Помнишь правило Flyway? `V2__seed.sql` уже применён, менять его нельзя. Поэтому создаём **новую** миграцию `src/main/resources/db/migration/V3__set_passwords.sql`. 📋 **Можно скопировать** ([готовый файл](code/src/main/resources/db/migration/V3__set_passwords.sql)):

```sql
-- У всех тестовых пользователей пароль: password
UPDATE users
SET password = '$2a$10$m9mQy7/JNWNlvBtDJk7egulqFSlmp4kUEjxXqFH0D2ZERb7vZQ4X6';
```

Подойдёт любой из двух хэшей — оба проверяются паролем `password`.

### Шаг 3. Пользователь для Spring Security

![Email — логин читателя → DbUserDetailsService — ищет запись в базе → CurrentUser — данные для Security.](../illustrations/07-security/shag-3-pol-zovatel-dlya-spring-security.svg)

Spring Security ничего не знает про нашу сущность `User`. Он работает с интерфейсом `UserDetails`: логин, хэш пароля и список прав. Сделаем класс-«переходник».

Создай пакет `dev.polka.security` и класс `CurrentUser` ([готовый файл](code/src/main/java/dev/polka/security/CurrentUser.java)). ⌨️ **Набери руками:**

```java
public class CurrentUser implements UserDetails {

    private final Long id;
    private final String email;
    private final String name;
    private final String passwordHash;
    private final Role role;

    public CurrentUser(User user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.name = user.getName();
        this.passwordHash = user.getPassword();
        this.role = user.getRole();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Role getRole() {
        return role;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    // Логином у нас служит email
    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    // Права пользователя. hasRole("ADMIN") ищет право с приставкой ROLE_: роль ADMIN → ROLE_ADMIN
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
}
```

Три метода с `@Override` — обязательная часть интерфейса `UserDetails`: логин, пароль, права. Остальные методы интерфейса (не заблокирован ли аккаунт и т. п.) уже реализованы по умолчанию. Наши собственные `getId()`, `getName()`, `isAdmin()` пригодятся контроллерам.

Теперь откуда брать пользователей. Класс `DbUserDetailsService` ([готовый файл](code/src/main/java/dev/polka/security/DbUserDetailsService.java)). ⌨️ **Набери руками:**

```java
@Service
public class DbUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    public DbUserDetailsService(UserRepository users) {
        this.users = users;
    }

    // Spring Security вызовет этот метод при входе с введённым email,
    // а пароль сам сравнит с хэшем через PasswordEncoder
    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return users.findByEmail(email.trim().toLowerCase())
                .map(CurrentUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден: " + email));
    }
}
```

Сравнивать пароли вручную не нужно — это сделает Spring Security. `email.trim().toLowerCase()` позволяет войти и как `ANNA@polka.dev`: email храним в нижнем регистре. `.map(CurrentUser::new)` превращает найденную сущность `User` в `CurrentUser`.

### Шаг 4. Правила безопасности

![Метод и путь — входящий запрос → Первое совпадение — правило цепочки → Решение — разрешить или отклонить.](../illustrations/07-security/shag-4-pravila-bezopasnosti.svg)

Создай в пакете `dev.polka.config` класс `SecurityConfig` ([готовый файл](code/src/main/java/dev/polka/config/SecurityConfig.java)). ⌨️ **Набери руками** — это главный код урока:

```java
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // без входа: регистрация, просмотр каталога, документация и страница ошибки
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/books/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // только администратор: изменять каталог и смотреть просрочки
                        .requestMatchers("/api/books/**", "/api/loans/overdue").hasRole("ADMIN")
                        // всё остальное — любой вошедший пользователь
                        .anyRequest().authenticated())
                // HTTP Basic: логин и пароль приходят в заголовке Authorization в КАЖДОМ запросе
                .httpBasic(Customizer.withDefaults())
                // сервер не создаёт сессий: каждый запрос проверяется заново
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF опасен, когда браузер сам прикладывает cookie сессии. Сессий у нас нет —
                // логин и пароль клиент передаёт явно, поэтому эта защита здесь не нужна
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    // Как хэшировать пароли: BCrypt — медленный алгоритм с солью
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

Что здесь происходит:

- **`SecurityFilterChain`** — «цепочка фильтров» из теории. Мы объявляем её бином, а Spring Security её использует.
- **`authorizeHttpRequests`** — правила доступа сверху вниз (теория, раздел 8). `/error` открыт, чтобы Spring мог показать ошибку (например, тот же 401) и сам не упёрся в запрет.
- **`httpBasic`** — способ входа: логин и пароль в заголовке.
- **`STATELESS`** — никаких сессий.
- **`PasswordEncoder`** — бин с BCrypt. Spring Security найдёт его сам и будет им проверять пароли. Им же мы будем хэшировать пароли при регистрации.

Откуда Spring Security знает про наш `DbUserDetailsService`? Он бин с интерфейсом `UserDetailsService`, и автоконфигурация подхватывает его сама. Заодно пропадёт временный пользователь `user` из шага 1.

**Сверка рабочего дерева после шага 4** · ветка `lesson-07-security`

```text
polka/
├── pom.xml                                              шаг 1
└── src/main/
    ├── resources/db/migration/V3__set_passwords.sql     шаг 2 · рядом с V1 и V2
    └── java/dev/polka/
        ├── security/
        │   ├── CurrentUser.java                         шаг 3
        │   └── DbUserDetailsService.java                шаг 3
        └── config/SecurityConfig.java                   шаг 4
```

Класс для пробного вычисления хэша в шаге 2 временный. После эксперимента в проекте остаётся SQL-миграция с хэшами.

### Шаг 5. Регистрация

![Поля регистрации — проверить данные → UserService — хэшировать пароль → Читатель — роль USER.](../illustrations/07-security/shag-5-registratsiya.svg)

Добавь в `UserRepository` метод по имени. ⌨️ **Набери руками:**

```java
boolean existsByEmail(String email);
```

Создай `UserService` в пакете `dev.polka.service` ([готовый файл](code/src/main/java/dev/polka/service/UserService.java)). ⌨️ **Набери руками:**

```java
@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User register(String email, String name, String rawPassword) {
        String normalizedEmail = email.trim().toLowerCase();
        if (users.existsByEmail(normalizedEmail)) {
            throw new BusinessRuleException("Пользователь с email " + normalizedEmail + " уже зарегистрирован");
        }
        // Храним не пароль, а его хэш: даже если базу украдут, паролей в ней не будет
        String passwordHash = passwordEncoder.encode(rawPassword);
        return users.save(new User(normalizedEmail, name.trim(), passwordHash, Role.USER));
    }
}
```

DTO для API — в пакете `dev.polka.api.dto`. ⌨️ **`RegisterRequest` набери руками** (снова тренируем валидацию), 📋 `UserResponse` можно скопировать:

```java
public record RegisterRequest(

        @NotBlank(message = "Укажите email")
        @Email(message = "Это не похоже на email")
        @Size(max = 255, message = "Email не длиннее 255 символов")
        String email,

        @NotBlank(message = "Укажите имя")
        @Size(max = 100, message = "Имя не длиннее 100 символов")
        String name,

        // BCrypt учитывает не больше 72 байт пароля, поэтому ограничиваем длину сверху
        @NotBlank(message = "Придумайте пароль")
        @Size(min = 8, max = 72, message = "Пароль — от 8 до 72 символов")
        String password) {
}
```

```java
// Пользователь в ответе API. Хэша пароля здесь нет — наружу он не уходит никогда
public record UserResponse(Long id, String email, String name, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getName(), user.getRole());
    }
}
```

И контроллер `AuthApiController` ([готовый файл](code/src/main/java/dev/polka/api/AuthApiController.java)). ⌨️ **Набери руками:**

```java
@RestController
@RequestMapping("/api/auth")
public class AuthApiController {

    private final UserService userService;

    public AuthApiController(UserService userService) {
        this.userService = userService;
    }

    // POST /api/auth/register — доступен без входа (см. SecurityConfig)
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(userService.register(request.email(), request.name(), request.password()));
    }

    // GET /api/auth/me — удобно проверить, что логин и пароль приняты
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal CurrentUser me) {
        return new UserResponse(me.getId(), me.getUsername(), me.getName(), me.getRole());
    }
}
```

### Шаг 6. Убираем заглушку X-User-Id

![Проверенный вход — контекст Security → Principal — получить id → LoanService — работает с этим читателем.](../illustrations/07-security/shag-6-ubiraem-zaglushku-x-user-id.svg)

В `LoanApiController` замени во всех методах `@RequestHeader(USER_HEADER) Long userId` на `@AuthenticationPrincipal CurrentUser me`, а `userId` — на `me.getId()`. Удали константу `USER_HEADER`. ⌨️ **Набери руками** ([готовый файл](code/src/main/java/dev/polka/api/LoanApiController.java)):

```java
// POST /api/loans  {"bookId": 5}  →  201 Created
@PostMapping
public ResponseEntity<LoanResponse> borrow(@AuthenticationPrincipal CurrentUser me,
                                           @Valid @RequestBody BorrowRequest request) {
    Loan loan = loanService.borrow(me.getId(), request.bookId());
    return ResponseEntity
            .created(URI.create("/api/loans/" + loan.getId()))
            .body(toResponse(loan));
}

// GET /api/loans/my  →  мои книги на руках
@GetMapping("/my")
public List<LoanResponse> myLoans(@AuthenticationPrincipal CurrentUser me) {
    return loanService.activeLoansOf(me.getId()).stream()
            .map(this::toResponse)
            .toList();
}
```

Остальные методы — `get` и `returnBook` — по тому же образцу. Сервисы менять не нужно: они и так принимали `userId`. Поменялось только то, откуда контроллер его берёт.

### Шаг 7. Кнопка Authorize в Swagger

![Swagger UI — окно Authorize → Basic Auth — учётные данные → Запрос — заголовок Authorization.](../illustrations/07-security/shag-7-knopka-authorize-v-swagger.svg)

Чтобы Swagger умел отправлять логин и пароль, опиши в `OpenApiConfig` схему безопасности. 📋 **Можно скопировать** ([готовый файл](code/src/main/java/dev/polka/config/OpenApiConfig.java)):

```java
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Полка API",
                version = "1.0",
                description = "Сервис общей библиотеки: каталог книг, выдача и возврат"),
        security = @SecurityRequirement(name = "basicAuth"))
@SecurityScheme(name = "basicAuth", type = SecuritySchemeType.HTTP, scheme = "basic")
public class OpenApiConfig {
}
```

Запусти приложение, открой http://localhost:8080/swagger-ui.html. Справа вверху появилась кнопка **Authorize**: введи `anna@polka.dev` и `password`, нажми **Authorize**. Теперь Swagger добавляет заголовок `Authorization` ко всем запросам.

### Шаг 8. Проверяем вход и права: Postman или curl

![Отчёт о должниках — доступ к одной операции. Читатель — 403 Forbidden. Администратор — 200 OK.](../illustrations/07-security/shag-8-proveryaem-vkhod-i-prava-postman-ili-curl.svg)

**Начни со свежей базы.** После проверок урока 05 у Анны на руках уже есть «Паттерны», и ответы ниже с твоими не сойдутся. Останови приложение → `docker compose down -v` → `docker compose up -d` → запусти приложение. Flyway накатит на пустую базу все три миграции, последней будет новая: `Migrating schema "public" to version "3 - set passwords"`. Без Docker: в pgAdmin удали базу `polka` и создай заново второй командой из `00-create-database.sql`.

#### Postman

![Authorization — выбрать Basic Auth → Send — вызвать /api/auth/me → Ответ — сверить профиль.](../illustrations/07-security/postman.svg)

Сначала один запрос руками ⌨️ — чтобы найти, где в Postman логин и пароль:

1. **+** → `GET` → `http://localhost:8080/api/auth/me` → **Send**. Ответ `401 Unauthorized`. Во вкладке **Headers** ответа есть `WWW-Authenticate: Basic realm="Realm", charset="UTF-8"`: так сервер подсказывает клиенту «представься через HTTP Basic».
2. Открой вкладку **Authorization** запроса → *Auth Type* **Basic Auth** → *Username* `anna@polka.dev`, *Password* `password` → **Send**. Ответ `200 OK` и данные Анны.
3. Открой вкладку **Headers** запроса и разверни скрытые автоматические заголовки. Среди них `Authorization: Basic YW5uYUBwb2xrYS5kZXY6cGFzc3dvcmQ=` — тот самый заголовок из теории. Postman собрал его из двух полей сам.
4. Поменяй пароль на неправильный → **Send** → снова `401`.

Остальные запросы — в готовой коллекции 📋 [`postman/polka-07-security.postman_collection.json`](postman/polka-07-security.postman_collection.json). Импортируй её так же, как в уроке 05: **Import** → перетащи файл. Коллекция урока 05 больше не пригодится: в ней запросы с `X-User-Id`, а его мы убрали. Её можно удалить (правый клик → **Delete**).

Главное новое в этой коллекции — **логин и пароль заданы на уровне папок**. Нажми на папку «2. Анна (USER)» → вкладка **Authorization**: там Basic Auth с логином и паролем Анны. А у запросов внутри папки на вкладке **Authorization** выбрано *Inherit auth from parent* — «взять у родителя», то есть у папки. Поэтому все запросы этой папки уходят от имени Анны, а запросы папки «4. Администратор» — от имени администратора. У папки «1. Без входа» стоит *No Auth*: её запросы уходят без логина и пароля.

Проходи коллекцию сверху вниз, сверяя ответы с проверками ниже и с **Test Results**.

#### curl

![Без учётных данных — 401 на /api/auth/me. Со своим логином — 200 и свой профиль.](../illustrations/07-security/curl.svg)

Логин и пароль передаёт флаг `-u логин:пароль`: curl сам соберёт из них заголовок `Authorization`. Пара флагов `-o /dev/null -w "%{http_code}\n"`, как в шаге 1, выводит только код ответа.

#### Проверки

![Без входа — 401. Недостаточно прав — 403. Разрешено — 200 для чтения.](../illustrations/07-security/proverki.svg)

**Без входа** (Postman: папка «1. Без входа»). Каталог открыт, а свои книги без логина не посмотреть:

```bash
curl -s -o /dev/null -w "%{http_code}\n" "http://localhost:8080/api/books?size=1"     # 200
curl -s -i http://localhost:8080/api/loans/my | head -3
```

```
HTTP/1.1 401
WWW-Authenticate: Basic realm="Realm", charset="UTF-8"
```

Заголовок `WWW-Authenticate` — подсказка сервера: «представься через HTTP Basic». Браузер в ответ на такой заголовок сам показывает окошко логина.

Регистрация тоже работает без входа:

```bash
curl -s -H "Content-Type: application/json" \
     -d '{"email":"Dasha@Polka.dev","name":"Даша","password":"secret123"}' \
     http://localhost:8080/api/auth/register
# {"id":6,"email":"dasha@polka.dev","name":"Даша","role":"USER"}      ← email в нижнем регистре, роль USER
```

Повторная регистрация с тем же email → 409 «уже зарегистрирован». Слишком короткий пароль → 400 с ошибкой у поля `password`:

```bash
curl -s -H "Content-Type: application/json" \
     -d '{"email":"dasha@polka.dev","name":"Даша","password":"secret123"}' \
     http://localhost:8080/api/auth/register                                  # 409
curl -s -H "Content-Type: application/json" \
     -d '{"email":"short@polka.dev","name":"Короткий","password":"123"}' \
     http://localhost:8080/api/auth/register                                  # 400
```

**Анна** (Postman: папка «2. Анна (USER)»):

```bash
# Кто я?
curl -s -u anna@polka.dev:password http://localhost:8080/api/auth/me
# {"id":2,"email":"anna@polka.dev","name":"Анна","role":"USER"}

# Анна берёт книгу — теперь без всяких X-User-Id: кто она, сервер узнал по логину и паролю
curl -s -u anna@polka.dev:password -H "Content-Type: application/json" \
     -d '{"bookId":5}' http://localhost:8080/api/loans

# Мои книги — теперь «мои» определяет сервер, подделать нельзя
curl -s -u anna@polka.dev:password http://localhost:8080/api/loans/my
```

**Права — 401 и 403 это разные вещи.** Postman: конец папки «2. Анна (USER)», затем папки «3. Борис (USER)», «4. Администратор» и «5. Неверный пароль».

| Запрос | Кто | Ответ | Почему |
|---|---|---|---|
| `GET /api/loans/overdue` | без логина | 401 | Не представилась |
| `GET /api/auth/me` | Анна с неверным паролем | 401 | Пароль не подошёл — аутентификация не пройдена |
| `GET /api/loans/overdue` | Анна | **403** | Представилась, но она не ADMIN |
| `POST /api/books` | Анна | 403 | Менять каталог может только ADMIN |
| `POST /api/loans/1/return` | Борис | 403, `Это чужая выдача` | Проверка в сервисе, `ForbiddenException` |
| `GET /api/loans/overdue` | администратор | 200 | Администратору можно |
| `PUT /api/books/1` с `"totalCopies": 1` | администратор | 409 | Права есть, но оба экземпляра «Чистого кода» на руках — это уже бизнес-правило |

```bash
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/api/loans/overdue                               # 401
curl -s -o /dev/null -w "%{http_code}\n" -u anna@polka.dev:nope http://localhost:8080/api/auth/me              # 401
curl -s -o /dev/null -w "%{http_code}\n" -u anna@polka.dev:password http://localhost:8080/api/loans/overdue    # 403
curl -s -o /dev/null -w "%{http_code}\n" -u anna@polka.dev:password -H "Content-Type: application/json" \
     -d '{"title":"Книга Анны","author":"Анна","totalCopies":1}' http://localhost:8080/api/books              # 403
curl -s -u boris@polka.dev:password -X POST http://localhost:8080/api/loans/1/return                          # 403 «Это чужая выдача»
curl -s -o /dev/null -w "%{http_code}\n" -u admin@polka.dev:password http://localhost:8080/api/loans/overdue   # 200
curl -s -u admin@polka.dev:password -X PUT -H "Content-Type: application/json" \
     -d '{"title":"Чистый код","author":"Роберт Мартин","publishedYear":2008,"totalCopies":1}' \
     http://localhost:8080/api/books/1                                                                        # 409
```

Администратор может менять каталог — добавить книгу и удалить её:

```bash
curl -s -u admin@polka.dev:password -H "Content-Type: application/json" \
     -d '{"title":"Изучаем SQL","author":"Алан Бьюли","totalCopies":1}' http://localhost:8080/api/books        # 201, у книги id 11
curl -s -o /dev/null -w "%{http_code}\n" -u admin@polka.dev:password -X DELETE http://localhost:8080/api/books/11   # 204
```

**Даша входит с паролем, который задала при регистрации** (Postman: папка «6. Даша (после регистрации)»):

```bash
curl -s -u dasha@polka.dev:secret123 http://localhost:8080/api/auth/me
# {"id":6,"email":"dasha@polka.dev","name":"Даша","role":"USER"}
```

Загляни в DBeaver в таблицу `users`: у всех пользователей в `password` лежат хэши, начинающиеся с `$2a$10$`. Хэш Даши отличается от остальных, хотя это тоже просто BCrypt.

### Шаг 9. Обновляем тесты

![Пользователь теста — задать роль → MockMvc — вызвать защищённый путь → andExpect — проверить доступ.](../illustrations/07-security/shag-9-obnovlyaem-testy.svg)

После подключения безопасности часть тестов из урока 06 упадёт: они не представляются. Исправим.

**`LoanApiControllerTest`** ([готовый файл](code/src/test/java/dev/polka/api/LoanApiControllerTest.java)). ⌨️ **Набери руками** изменения:

```java
@WebMvcTest(LoanApiController.class)
@Import({SecurityConfig.class, ClockConfig.class}) // наши настройки безопасности и часы
class LoanApiControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    LoanService loanService;

    final CurrentUser anna = currentUser(2L, "Анна", Role.USER);
    final CurrentUser admin = currentUser(1L, "Администратор", Role.ADMIN);

    @Test
    void borrowReturns201AndLocation() throws Exception {
        when(loanService.borrow(2L, 6L)).thenReturn(loan(100L, 2L, "Анна", 6L, "Рефакторинг"));

        mvc.perform(post("/api/loans")
                        .with(user(anna))          // запрос от имени вошедшей Анны
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/loans/100"));
    }

    @Test
    void borrowWithoutLoginReturns401() throws Exception {
        mvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(loanService); // до сервиса запрос даже не дошёл
    }

    @Test
    void overdueForReaderReturns403() throws Exception {
        mvc.perform(get("/api/loans/overdue").with(user(anna)))
                .andExpect(status().isForbidden());
    }

    @Test
    void overdueForAdminReturns200() throws Exception {
        when(loanService.overdue()).thenReturn(List.of());

        mvc.perform(get("/api/loans/overdue").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    static CurrentUser currentUser(Long id, String name, Role role) {
        User user = new User(name + "@polka.dev", name, "hash", role);
        ReflectionTestUtils.setField(user, "id", id);
        return new CurrentUser(user);
    }

    static Loan loan(Long loanId, Long userId, String userName, Long bookId, String title) {
        User user = new User(userName + "@polka.dev", userName, "hash", Role.USER);
        ReflectionTestUtils.setField(user, "id", userId);
        Book book = new Book(title, "Автор", 2018, 1);
        ReflectionTestUtils.setField(book, "id", bookId);
        LocalDateTime now = LocalDateTime.now();
        Loan loan = new Loan(user, book, now, now.plusDays(14));
        ReflectionTestUtils.setField(loan, "id", loanId);
        return loan;
    }
}
```

- `@Import(SecurityConfig.class)` — срез `@WebMvcTest` не подключает наши `@Configuration`-классы. Без этой строки в тесте работали бы настройки безопасности по умолчанию, а не наши правила.
- `.with(user(anna))` — помощник из `spring-security-test`: «выполни запрос так, будто Анна уже вошла». Пароль проверять не нужно, мы тестируем правила доступа и контроллер.

📋 **`LibraryFlowTest`** ([готовый файл](code/src/test/java/dev/polka/LibraryFlowTest.java)) можно скопировать. Теперь сквозной сценарий начинается с регистрации нового читателя, а дальше все запросы идут с его логином и паролем:

```java
Consumer<HttpHeaders> asNewReader = headers -> headers.setBasicAuth("flow@polka.dev", "secret123");
```

Запусти все тесты:

```bash
./mvnw test
# Tests run: 29, Failures: 0, Errors: 0, Skipped: 0
```

**Сверка рабочего дерева после шага 9** · ветка `lesson-07-security`

```text
polka/
└── src/
    ├── main/java/dev/polka/
    │   ├── repository/UserRepository.java               шаг 5
    │   ├── service/UserService.java                     шаг 5
    │   ├── api/
    │   │   ├── AuthApiController.java                   шаг 5
    │   │   ├── dto/
    │   │   │   ├── RegisterRequest.java                 шаг 5
    │   │   │   └── UserResponse.java                    шаг 5
    │   │   └── LoanApiController.java                   шаг 6 · текущий читатель
    │   └── config/OpenApiConfig.java                    шаг 7 · HTTP Basic
    └── test/java/dev/polka/
        ├── api/LoanApiControllerTest.java               шаг 9 · обновлены
        └── LibraryFlowTest.java                         шаг 9 · обновлены
```

Шаг 8 меняет тестовые данные в PostgreSQL. Результат смотри в ответах API.

---

## Проверь себя

![Логин — профиль текущего читателя. Регистрация — роль USER. Права — отчёт только для ADMIN.](../illustrations/07-security/prover-sebya.svg)

- [ ] Без логина API отвечает 401, с чужой ролью — 403.
- [ ] Ты прошла проверки шага 8 в Postman или curl. Если в Postman — коллекция урока 07 целиком на свежей базе даёт все проверки зелёными.
- [ ] В таблице `users` лежат BCrypt-хэши, а не пароли.
- [ ] Регистрация работает, и новый пользователь может войти.
- [ ] Заголовок `X-User-Id` больше нигде не используется.
- [ ] Все 29 тестов зелёные.

## Сверься с готовым кодом

![Симптом — найти шаг урока → Папка code — открыть файл из этого шага → Сравнение — проверить разницу в поведении.](../illustrations/shared/sver-sya-s-gotovym-kodom.svg)

[code/](code/) — полностью рабочий проект урока. Сравнить со своим в IDEA: **Compare Directories** (`Ctrl+D`).

## Частые ошибки

![401 — проверь учётные данные. 403 — проверь роль и владельца. Каталог закрыт — проверь порядок правил.](../illustrations/07-security/chastye-oshibki.svg)

| Симптом | Причина | Что делать |
|---|---|---|
| Все запросы — 401, даже с правильным паролем | В базе нет хэшей (не применилась V3) или пароль хэширован не BCrypt | Проверь `flyway_schema_history` и поле `password` в DBeaver |
| Администратор получает 403 | Роль возвращается без приставки `ROLE_` | `new SimpleGrantedAuthority("ROLE_" + role.name())` |
| Каталог без логина — 401 | Правило `hasRole("ADMIN")` для `/api/books/**` стоит выше правила для `GET` | Порядок: сначала частные правила, потом общие |
| `@AuthenticationPrincipal` приходит `null` | В тесте используется `@WithMockUser` (там другой тип пользователя) | Используй `.with(user(currentUser))` с нашим `CurrentUser` |
| `Migration checksum mismatch for migration version 2` | Хэши вписали в `V2__seed.sql` | Верни V2 как было, хэши — только в новой миграции V3 |
| Swagger просит пароль окошком браузера | Не описана схема `basicAuth` в `OpenApiConfig` | Шаг 7, затем кнопка **Authorize** |
| «Анна берёт книгу» отвечает 409 «уже у вас на руках» | База осталась после урока 05, там Анна уже взяла «Паттерны» | Пересоздай базу (начало шага 8) |
| Postman: запрос из коллекции отвечает 401, хотя логин верный | У запроса во вкладке **Authorization** выбрано *No Auth* вместо *Inherit auth from parent* | Верни *Inherit auth from parent*: логин и пароль задаёт папка |

## Сохрани работу

![Ветка урока — сохранить коммиты → Pull request — проверить и слить → Локальная main — забрать изменения.](../illustrations/shared/sokhrani-rabotu.svg)

```bash
git add .  # подготовить изменения в корне проекта и его подпапках
# Сохранить подготовленные правки в локальной истории с сообщением после -m.
git commit -m "Spring Security: вход по HTTP Basic, роли USER/ADMIN, BCrypt-пароли, регистрация"
git push -u origin lesson-07-security  # отправить ветку на GitHub и связать её с удалённой веткой
```

Открой pull request и слей его в `main`. Запиши в `NOTES.md` про Spring Security и BCrypt.

## Как рассказать на собеседовании

![Личность — проверка пароля → Роль — право на операцию → Владелец — право на конкретную выдачу.](../illustrations/07-security/kak-rasskazat-na-sobesedovanii.svg)

> «API защищено Spring Security. Пользователи хранятся в базе, пароли — только в виде BCrypt-хэшей с солью. Пользователя для Spring Security загружает мой `UserDetailsService`, а сравнение паролей делает `PasswordEncoder`. API работает без сессий: логин и пароль приходят в каждом запросе по HTTP Basic, поэтому CSRF-защита для него не нужна. Роли две — `USER` и `ADMIN`: правила доступа к адресам описаны в `SecurityFilterChain`, а правило „вернуть книгу может только владелец или админ“ проверяется в сервисе. В тестах проверяю и 401 без логина, и 403 без прав. Руками — коллекцией Postman, где запросы разложены по папкам от имени разных пользователей: читателя, администратора, анонима.»

**В резюме:** Spring Security (аутентификация, авторизация, роли), BCrypt, HTTP Basic.

---

## Топ-10 вопросов с собеседований

![BCrypt — хранение паролей. HTTP Basic — передача учётных данных. Principal — проверенный пользователь.](../illustrations/07-security/top-10-voprosov-s-sobesedovaniy.svg)

<details><summary>1. Чем аутентификация отличается от авторизации?</summary>

![Кто это? — аутентификация → Что разрешено? — авторизация → Контроллер — выполняет запрос.](../illustrations/07-security/2-autentifikatsiya-i-avtorizatsiya.svg)

Аутентификация — проверка, кто ты (логин и пароль, токен). Авторизация — проверка, что тебе можно (роли и права). Сначала аутентификация, потом авторизация.
</details>

<details><summary>2. Чем 401 отличается от 403?</summary>

![Без входа — 401. Недостаточно прав — 403. Разрешено — 200 для чтения.](../illustrations/07-security/proverki.svg)

401 Unauthorized — пользователь не аутентифицирован: не передал учётные данные или они неверные. 403 Forbidden — аутентифицирован, но прав на это действие нет.
</details>

<details><summary>3. Как правильно хранить пароли?</summary>

![Пароль при регистрации — ввод читателя → BCrypt — соль и хэширование → База — только хэш пароля.](../illustrations/07-security/3-kak-khranit-paroli.svg)

Никогда не в открытом виде и не через быстрые хэши (MD5, SHA-256). Только медленной хэш-функцией с солью: BCrypt, Argon2, scrypt. Соль делает хэши одинаковых паролей разными, медленность делает перебор слишком дорогим. Хэширование — не шифрование: хэш невозможно «расшифровать».
</details>

<details><summary>4. Как устроен Spring Security?</summary>

![HTTP-запрос — вход в приложение → Цепочка фильтров — проверки безопасности → Контроллер — разрешённый запрос.](../illustrations/07-security/4-kak-ustroen-spring-security.svg)

Это цепочка сервлетных фильтров перед DispatcherServlet. Фильтры достают учётные данные из запроса, через `UserDetailsService` загружают пользователя, через `PasswordEncoder` проверяют пароль, кладут пользователя в `SecurityContext` и проверяют права доступа. Настраивается бином `SecurityFilterChain`.
</details>

<details><summary>5. Что такое UserDetailsService и PasswordEncoder?</summary>

![UserDetailsService — загрузить по логину → PasswordEncoder — сверить пароль и хэш → Principal — подтверждённая личность.](../illustrations/07-security/otvet-5-chto-takoe-userdetailsservice-i-passwordencoder.svg)

`UserDetailsService` — интерфейс с методом `loadUserByUsername`: по логину возвращает `UserDetails` (логин, хэш пароля, права). Его реализуют, чтобы Spring Security брал пользователей из своей базы. `PasswordEncoder` хэширует пароли (`encode`) и сравнивает введённый пароль с хэшем (`matches`); обычно `BCryptPasswordEncoder`.
</details>

<details><summary>6. Что такое HTTP Basic? Безопасно ли это?</summary>

![Basic Auth — логин и пароль в заголовке. HTTPS — шифрование при передаче.](../illustrations/07-security/otvet-6-chto-takoe-http-basic-bezopasno-li-eto.svg)

Способ передать логин и пароль в заголовке `Authorization: Basic base64(логин:пароль)` в каждом запросе. Base64 — не шифрование, поэтому HTTP Basic допустим только поверх HTTPS. Простой, stateless, подходит для API и внутренних сервисов.
</details>

<details><summary>7. Чем сессия отличается от JWT?</summary>

![Сессия — сервер хранит состояние входа. JWT — сервер проверяет подпись и срок.](../illustrations/07-security/6-sessii-i-tokeny-kakie-eshche-byvayut-sposoby-vkhoda.svg)

Сессия: состояние хранится на сервере, браузер носит идентификатор сессии в cookie (`JSESSIONID`); выйти легко — удалить сессию. JWT: подписанный токен с данными пользователя хранится у клиента и передаётся в заголовке `Authorization: Bearer`; сервер только проверяет подпись и ничего не хранит, но отозвать токен до истечения срока сложно.
</details>

<details><summary>8. Что такое CSRF и когда защиту от него отключают?</summary>

![Форма — получает CSRF-токен → Отправка — токен вместе с данными → Сервер — сверяет токен.](../illustrations/07-security/7-csrf-ataka-o-kotoroy-sprosyat.svg)

Атака, при которой чужой сайт заставляет браузер отправить запрос на наш сайт, а браузер сам прикладывает cookie сессии. Защита — CSRF-токен в формах. Для stateless API без сессионных cookie (HTTP Basic, JWT в заголовке) защиту обычно отключают: браузер не приложит учётные данные к чужому запросу сам.
</details>

<details><summary>9. Чем hasRole отличается от hasAuthority?</summary>

![hasRole("ADMIN") — добавляет префикс ROLE_. hasAuthority — сверяет полное имя права.](../illustrations/07-security/otvet-9-chem-hasrole-otlichaetsya-ot-hasauthority.svg)

Роль — это право с приставкой `ROLE_`. `hasRole("ADMIN")` проверяет право `ROLE_ADMIN`, а `hasAuthority("ROLE_ADMIN")` — то же самое, но имя пишется полностью. `hasAuthority` используют и для прав без приставки (например, `book:write`).
</details>

<details><summary>10. Как получить текущего пользователя в контроллере?</summary>

![Spring Security — проверил вход → CurrentUser — id и роль → Контроллер — получает principal.](../illustrations/07-security/9-authenticationprincipal-kto-seychas-rabotaet-s-api.svg)

Параметром с аннотацией `@AuthenticationPrincipal` — придёт объект `UserDetails` того, кто прошёл аутентификацию. Вне контроллера — через `SecurityContextHolder.getContext().getAuthentication()`.
</details>

---

Дальше: [Урок 08. Веб-страницы](../08-web-pages/LESSON.md)
