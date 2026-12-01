# Урок 08. Веб-страницы: Spring MVC и Thymeleaf

![Как каталог превращается в страницу. Контроллер передаёт книги в шаблон Thymeleaf.](../illustrations/08-web-pages/cover.svg)

> **Зачем для собеседования:** паттерн MVC, разница между `@Controller` и `@RestController`, серверный рендеринг против SPA, вход через форму, сессии и CSRF — всё это спрашивают. Сам Thymeleaf на собеседованиях спрашивают редко, поэтому шаблоны можно в основном копировать, а внимание уделить контроллерам и безопасности.
> **Время:** около 4 часов.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

У «Полки» появится сайт для людей, а не только API для программ:

- каталог с поиском, постраничным выводом и кнопкой «Взять»;
- страница «Мои книги» с подсветкой просроченных и кнопкой «Вернуть»;
- страницы администратора: добавить и изменить книгу (с проверкой полей), удалить, список должников;
- вход через форму, регистрация и выход;
- аккуратные страницы ошибок 403 и 404.

![Каталог глазами администратора](../09-github/code/docs/screenshots/catalog.png)

---

## Часть 1. Теория

![Запрос браузера — открыть каталог → Модель — книги и параметры → Представление — HTML для браузера.](../illustrations/08-web-pages/chast-1-teoriya.svg)

> Около 40 минут чтения.

### 1. Как сайт получает HTML: сервер или браузер

![Серверный HTML — браузер получает страницу. Клиентский рендеринг — браузер собирает её из данных.](../illustrations/08-web-pages/1-kak-sayt-poluchaet-html-server-ili-brauzer.svg)

Есть два способа показать пользователю страницу с данными.

**Серверный рендеринг** (Server-Side Rendering). Сервер сам собирает готовую HTML-страницу — шаблон плюс данные из базы — и отправляет её браузеру. Браузер просто показывает то, что пришло. Так мы сделаем «Полку». Инструмент — **Thymeleaf**: HTML-шаблоны, в которые Spring подставляет данные.

**SPA** (Single Page Application, одностраничное приложение). Сервер отдаёт только JSON через API (как наш из урока 05), а страницу в браузере рисует JavaScript-приложение на React, Vue или Angular. Этим обычно занимается отдельный фронтенд-разработчик.

| | Серверный рендеринг (Thymeleaf) | SPA (React и др.) |
|---|---|---|
| Кто собирает страницу | Сервер | JavaScript в браузере |
| Что передаётся | Готовый HTML | JSON |
| Нужен ли отдельный фронтенд | Нет, всё в одном приложении | Да |
| Интерактивность | Каждое действие — новая страница | Страница обновляется без перезагрузки |
| Где встречается | Админки, внутренние системы, простые сайты | Большинство современных публичных продуктов |

Самое интересное в «Полке»: **API и страницы работают на одних и тех же сервисах**. Правило «не больше 3 книг» написано один раз в `LoanService`, а пользуются им и `LoanApiController`, и контроллеры страниц. Вот зачем мы в уроке 05 держали логику в сервисах, а не в контроллерах.

### 2. Паттерн MVC

![Controller — обрабатывает GET → Model — содержит данные → View — строит страницу.](../illustrations/08-web-pages/2-pattern-mvc.svg)

**MVC** (Model — View — Controller) — способ разделить код веб-приложения на три роли:

- **Model** (модель) — данные, которые нужно показать: список книг, текущий пользователь, текст ошибки.
- **View** (представление) — как их показать: HTML-шаблон.
- **Controller** (контроллер) — принимает запрос, вызывает сервис, кладёт данные в модель и выбирает, какой шаблон показать.

В Spring это выглядит так:

```java
@Controller
public class CatalogController {

    @GetMapping("/")
    public String catalog(Model model) {
        model.addAttribute("books", bookService.search("", 0, 5));   // Model: кладём данные
        return "catalog";                                              // View: имя шаблона
    }
}
```

Контроллер возвращает **имя шаблона** — строку `"catalog"`. Spring найдёт файл `src/main/resources/templates/catalog.html`, передаст ему модель, Thymeleaf соберёт HTML, и браузер получит готовую страницу.

### 3. @Controller и @RestController

![@Controller — имя шаблона для MVC. @RestController — данные в теле ответа.](../illustrations/08-web-pages/3-controller-i-restcontroller.svg)

Разницу спрашивают на собеседованиях очень часто:

- **`@RestController`** — результат метода **и есть ответ**. Вернул объект — клиент получит его как JSON. Вернул строку — получит строку.
- **`@Controller`** — результат метода — это **имя шаблона**. Вернул `"catalog"` — клиент получит HTML, собранный из `catalog.html`.

`@RestController` — это просто `@Controller` + `@ResponseBody` («положи результат прямо в тело ответа»).

### 4. Thymeleaf за 10 минут

![Список книг — модель контроллера → th:each — повторяет строку → HTML — список в браузере.](../illustrations/08-web-pages/4-thymeleaf-za-10-minut.svg)

Шаблон Thymeleaf — это обычный HTML с дополнительными атрибутами `th:...`. Если открыть файл просто в браузере, он покажет пример данных. А когда страницу собирает сервер, атрибуты `th:` заменяются настоящими данными. Такие шаблоны называют «естественными».

Главные конструкции на примерах из «Полки»:

```html
<!-- Вывести текст: содержимое тега заменится значением -->
<td th:text="${book.title}">Чистый код</td>

<!-- Цикл: строка таблицы для каждой книги -->
<tr th:each="book : ${books.content}"> ... </tr>

<!-- Условие: показать элемент, только если условие истинно -->
<p th:if="${loans.empty}">У вас нет книг на руках.</p>
<table th:unless="${loans.empty}"> ... </table>

<!-- Ссылка с параметрами: получится /?query=код&page=1 -->
<a th:href="@{/(query=${query}, page=${books.number + 1})}">Вперёд →</a>

<!-- Адрес с переменной: получится /books/5/borrow -->
<form th:action="@{/books/{id}/borrow(id=${book.id})}" method="post"> ... </form>

<!-- Склеить текст с данными: получится «1 из 2» -->
<td th:text="|${book.available} из ${book.totalCopies}|">1 из 2</td>

<!-- Значение по умолчанию: если год null, показать прочерк -->
<td th:text="${book.publishedYear} ?: '—'">2008</td>

<!-- Отформатировать дату -->
<td th:text="${#temporals.format(loan.dueAt, 'dd.MM.yyyy')}">15.09.2026</td>
```

- `${...}` — взять данные из модели. `${book.title}` вызовет `book.getTitle()`.
- `@{...}` — построить адрес внутри приложения.
- `|...|` — текст с подстановками.

**Фрагменты** — общие куски страниц (шапка, меню), чтобы не копировать их в каждый шаблон. В `fragments.html` кусок помечают `th:fragment="nav"`, а в других страницах вставляют так: `<header th:replace="~{fragments :: nav}"></header>`.

Этого достаточно, чтобы читать и править шаблоны «Полки».

### 5. Формы и привязка данных

![Поля HTML — названия и значения → BookForm — привязка данных → BindingResult — ошибки по полям.](../illustrations/08-web-pages/5-formy-i-privyazka-dannykh.svg)

Когда пользователь заполняет форму и нажимает «Сохранить», браузер отправляет POST-запрос с полями формы: `title=Изучаем+SQL&author=...`. Spring умеет сам положить эти поля в объект — это называется **привязка данных** (data binding):

```java
@PostMapping("/books")
public String createBook(@Valid @ModelAttribute("form") BookForm form,   // поля формы → объект BookForm
                         BindingResult bindingResult,                     // результат проверки
                         RedirectAttributes flash) {
    if (bindingResult.hasErrors()) {
        return "admin/book-form";      // показать ту же форму, уже с ошибками
    }
    ...
}
```

- **`@ModelAttribute("form")`** — «собери объект `BookForm` из полей запроса». Поле формы `name="title"` попадёт в `setTitle(...)`.
- **`@Valid`** — проверить объект аннотациями, как в API.
- **`BindingResult`** — результат проверки. Он должен идти **сразу после** проверяемого объекта. Если его нет, при ошибке валидации Spring сразу вернёт 400. Если есть — ошибки попадут в него, и мы сами решим, что делать: обычно снова показать форму.

Почему для формы отдельный класс `BookForm` с геттерами и сеттерами, а не record `BookRequest` из API? Thymeleaf заполняет поля формы через геттеры, а Spring — через сеттеры. К тому же форма в браузере и JSON в API — разные «входы» со своими требованиями, и им полезно быть независимыми.

В шаблоне форма связывается с объектом так:

```html
<form th:action="@{/admin/books}" th:object="${form}" method="post">
    <input type="text" th:field="*{title}">                                        <!-- name, id и value поля title -->
    <small th:if="${#fields.hasErrors('title')}" th:errors="*{title}">Ошибка</small> <!-- текст ошибки у поля -->
</form>
```

`th:field="*{title}"` сам проставит полю `name="title"` и текущее значение. Поэтому после ошибки пользователь не теряет то, что уже ввёл.

### 6. Post / Redirect / Get и flash-сообщения

![Браузер и Контроллер страниц. POST · отправить форму → 302 · новый адрес в Location → GET · открыть страницу → 200 · HTML с результатом.](../illustrations/08-web-pages/6-post-redirect-get-i-flash-soobshcheniya.svg)

Пользователь нажал «Взять», браузер отправил POST. Если в ответ сразу отдать HTML-страницу, возникнет неприятность: пользователь нажмёт F5, браузер предложит «отправить данные повторно» — и выдаст вторую книгу.

Решение — паттерн **Post / Redirect / Get (PRG)**:

```
POST /books/5/borrow  ──▶  сервер выдал книгу и отвечает: «302, иди на /»
GET /                  ──▶  браузер сам загружает каталог
```

После POST сервер отвечает **редиректом** (код 302 — «иди на другой адрес»), и браузер загружает страницу обычным GET. Теперь F5 просто повторит безобидный GET. В Spring редирект — это возврат строки `"redirect:/"`.

Как показать сообщение «Книга теперь у вас»? В модель класть бесполезно: после редиректа будет новый запрос с пустой моделью. Для этого есть **flash-атрибуты** — данные, которые переживают ровно один редирект:

```java
flash.addFlashAttribute("success", "Книга «" + title + "» теперь у вас на 14 дней");
return "redirect:/";
```

Spring на мгновение сохранит сообщение в сессии, покажет его на следующей странице один раз и удалит.

### 7. Вход через форму: сессия и cookie

![Форма входа — логин и пароль → Сессия — сервер запомнил вход → Cookie — браузер возвращает JSESSIONID.](../illustrations/08-web-pages/7-vkhod-cherez-formu-sessiya-i-cookie.svg)

Для API мы сделали HTTP Basic: пароль в каждом запросе. Для людей в браузере так неудобно. Для них работает **вход через форму + сессия**:

1. Пользователь открывает `/my`, но ещё не вошёл. Spring Security перенаправляет его на `/login`.
2. Пользователь вводит email и пароль. Форма отправляется `POST /login`. Этот запрос обрабатывает **сам Spring Security**, свой метод писать не нужно.
3. Пароль верный — Spring создаёт **сессию** и запоминает в ней пользователя. Браузер получает cookie `JSESSIONID` с номером сессии.
4. Браузер возвращается на `/my`, по дороге отправив cookie. Теперь Spring видит: «это сессия Анны».
5. Все следующие запросы браузер отправляет с этой cookie сам. Пароль больше не нужен до выхода.
6. Выход — `POST /logout`: сессия удаляется.

Неверный пароль — Spring Security вернёт на `/login?error`, после выхода — на `/login?logout`. Мы показываем по этим параметрам сообщения на странице входа.

### 8. Две цепочки безопасности в одном приложении

![Входящий путь — выбор цепочки. /api/** — HTTP Basic. Страницы — форма и сессия.](../illustrations/08-web-pages/8-dve-tsepochki-bezopasnosti-v-odnom-prilozhenii.svg)

Теперь у «Полки» два вида клиентов, и им нужна разная безопасность:

| | API (`/api/**`) | Страницы (всё остальное) |
|---|---|---|
| Кто клиент | Программы: Postman, фронтенд, тесты | Люди в браузере |
| Как входят | HTTP Basic в каждом запросе | Форма входа, потом сессия в cookie |
| Сессии | Нет (stateless) | Есть |
| Защита от CSRF | Не нужна | **Нужна** (есть cookie) |

Spring Security позволяет объявить **несколько** `SecurityFilterChain` и развести запросы между ними:

```java
@Bean
@Order(1)                                 // проверяется первой
public SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
    http.securityMatcher("/api/**")       // эта цепочка — только для адресов /api/...
        ...                               // HTTP Basic, без сессий, без CSRF
}

@Bean
@Order(2)
public SecurityFilterChain webSecurity(HttpSecurity http) throws Exception {
    http ...                              // всё остальное: форма входа, сессия, CSRF включён
}
```

`securityMatcher("/api/**")` говорит, какие запросы обслуживает цепочка. `@Order` задаёт порядок проверки: запрос достаётся первой подходящей цепочке.

### 9. CSRF на страницах — теперь включён

![Thymeleaf — скрытое поле формы → POST — данные и токен → Фильтр CSRF — сверка токена.](../illustrations/08-web-pages/9-csrf-na-stranitsakh-teper-vklyuchen.svg)

В уроке 07 мы разбирали атаку CSRF: чужой сайт отправляет форму на наш сайт, а браузер сам прикладывает cookie сессии. Теперь у нас есть сессии в cookie, значит, защита нужна, и для цепочки страниц она **включена по умолчанию**.

Как это работает: в каждую форму на наших страницах добавляется скрытое поле со случайным CSRF-токеном. Когда форма приходит на сервер, Spring сверяет токен с тем, что лежит в сессии. Чужой сайт этот токен не знает, поэтому его подделанный запрос отклоняется с кодом 403.

Нам почти ничего не нужно делать: **`th:action` сам добавляет скрытое поле с токеном** в каждую форму. Открой исходный код любой страницы со формой (`Ctrl+U` в браузере), и ты его увидишь:

```html
<input type="hidden" name="_csrf" value="HGcmq7OTTyex..."/>
```

Поэтому формы всегда пишем через `th:action`, а не через обычный `action`. Иначе токена не будет, и сервер отклонит запрос.

### 10. Показать или спрятать кнопку — ещё не безопасность

![Шаблон — учитывает роль для кнопки. Сервер — проверяет право на запрос.](../illustrations/08-web-pages/10-pokazat-ili-spryatat-knopku-eshche-ne-bezopasnost.svg)

На страницах нужно прятать то, что пользователю недоступно: читатель не должен видеть ссылку «Добавить книгу». Для этого есть расширение Thymeleaf для Spring Security:

```html
<li sec:authorize="hasRole('ADMIN')"><a th:href="@{/admin/books/new}">Добавить книгу</a></li>
<li sec:authorize="isAuthenticated()">Выйти (<span sec:authentication="principal.name">Анна</span>)</li>
<li sec:authorize="isAnonymous()"><a th:href="@{/login}">Войти</a></li>
```

**Важно понимать:** спрятать ссылку — это только удобство, а не защита. Любой может набрать `/admin/books/new` вручную в адресной строке. Настоящая защита — правило `.requestMatchers("/admin/**").hasRole("ADMIN")` в `SecurityConfig`. Интерфейс только не показывает лишнего, а сервер всё равно проверяет каждый запрос.

### 11. Страницы ошибок

![403 — нет права на страницу. 404 — страница или книга не найдена.](../illustrations/08-web-pages/11-stranitsy-oshibok.svg)

Если пользователь откроет несуществующую страницу, Spring Boot покажет свою стандартную страницу-заглушку («Whitelabel Error Page»). Чтобы показать свою, достаточно положить шаблон `templates/error.html`: Spring Boot сам использует его для любых ошибок и передаст в модель код (`status`).

Наши исключения на страницах (`NotFoundException` — например, открыли редактирование несуществующей книги) перехватывает `WebErrorHandler` — такой же `@ControllerAdvice`, как у API, но для пакета `dev.polka.web`. Он показывает `error.html` с понятным текстом вместо JSON.

---

## Часть 2. Практика

![Шаблоны — каталог и формы → Контроллеры — связать с сервисами → Браузер — проверить выдачу.](../illustrations/08-web-pages/chast-2-praktika.svg)

### Шаг 0. Ветка под урок

![main — перейти в основную ветку → git pull — забрать изменения → lesson-08-web-pages — создать ветку урока.](../illustrations/08-web-pages/shag-0-vetka-pod-urok.svg)

```bash
git switch main && git pull  # перейти на main и при успехе забрать изменения с GitHub
git switch -c lesson-08-web-pages  # создать от main ветку этого урока и перейти в неё
```

### Шаг 1. Зависимости

![Thymeleaf — HTML из шаблонов. Security dialect — условия по роли.](../illustrations/08-web-pages/shag-1-zavisimosti.svg)

📋 **Можно скопировать** в `pom.xml` ([готовый pom](code/pom.xml)):

```xml
<!-- Thymeleaf: HTML-шаблоны, которые заполняются данными на сервере -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-thymeleaf</artifactId>
</dependency>

<!-- Атрибуты sec:authorize и sec:authentication в шаблонах Thymeleaf -->
<dependency>
    <groupId>org.thymeleaf.extras</groupId>
    <artifactId>thymeleaf-extras-springsecurity6</artifactId>
</dependency>
```

И тестовый стартер для Thymeleaf:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-thymeleaf-test</artifactId>
    <scope>test</scope>
</dependency>
```

### Шаг 2. Две цепочки безопасности

![/api/** — первая цепочка, Basic. Другие пути — вторая цепочка, formLogin.](../illustrations/08-web-pages/shag-2-dve-tsepochki-bezopasnosti.svg)

⌨️ **Набери руками** новую версию `SecurityConfig` ([готовый файл](code/src/main/java/dev/polka/config/SecurityConfig.java)). Цепочка для API — это твоя цепочка из урока 07, к которой добавились `@Order(1)` и `securityMatcher`. Цепочка для страниц — новая:

```java
@Configuration
public class SecurityConfig {

    // Цепочка №1 — REST API (/api/**): HTTP Basic в каждом запросе, без сессий, без CSRF
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/books/**").permitAll()
                        .requestMatchers("/api/books/**", "/api/loans/overdue").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    // Цепочка №2 — HTML-страницы: форма входа, сессия в cookie, CSRF включён по умолчанию
    @Bean
    @Order(2)
    public SecurityFilterChain webSecurity(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/register", "/css/**", "/error").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login") // наша страница входа вместо стандартной
                        .permitAll())
                .logout(Customizer.withDefaults()); // POST /logout → выход → /login?logout
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

- `.formLogin(form -> form.loginPage("/login").permitAll())` — вход через форму, страница входа наша (её мы сейчас сделаем), и она доступна всем.
- `.logout(...)` — `POST /logout` завершает сессию.
- `/admin/**` — только администратору. Это и есть настоящая защита админских страниц.

### Шаг 3. Настройка сессии

![Вход через форму — создаётся сессия → Браузер — возвращает cookie → Тайм-аут — сессия истекает.](../illustrations/08-web-pages/shag-3-nastroyka-sessii.svg)

📋 **Можно скопировать** в `application.yml`, в блок `server`:

```yaml
server:
  port: 8080
  servlet:
    session:
      # Номер сессии — только в cookie. Без этого после первого редиректа
      # Tomcat допишет его прямо в адрес: /;jsessionid=E7BE1C9F...
      tracking-modes: cookie
```

Номер сессии в адресной строке — плохая практика: он попадает в историю браузера и в ссылки, которыми делятся. С этой настройкой он живёт только в cookie.

### Шаг 4. Шаблоны и стили

![templates — HTML с выражениями. static/css — файл стилей. Браузер — применяет CSS к HTML.](../illustrations/08-web-pages/shag-4-shablony-i-stili.svg)

Шаблоны лежат в `src/main/resources/templates`, стили — в `src/main/resources/static/css`. Всё из папки `static` Spring отдаёт как есть: файл `static/css/polka.css` будет доступен по адресу `/css/polka.css`. Для красоты подключаем **Pico CSS** — библиотеку стилей, которая делает обычный HTML аккуратным почти без классов.

📋 **Можно скопировать** из [готовых файлов](code/src/main/resources/templates) (прочитай каждый — это понадобится, чтобы объяснить, как всё работает):

| Файл | Что это |
|---|---|
| `fragments.html` | Общие куски: `<head>` со стилями, шапка с меню (`sec:authorize`), блок flash-сообщений |
| `my-loans.html` | Мои книги: таблица, подсветка просроченных, кнопка «Вернуть» |
| `admin/overdue.html` | Должники для администратора с кнопкой «Отметить возврат» |
| `register.html` | Форма регистрации |
| `error.html` | Страница ошибки: текст подбирается по коду (403, 404) |
| `static/css/polka.css` | Несколько своих стилей поверх Pico |

⌨️ **Набери руками `catalog.html`** — на нём тренируем главные конструкции Thymeleaf ([готовый файл](code/src/main/resources/templates/catalog.html)):

```html
<!DOCTYPE html>
<html lang="ru" data-theme="light" xmlns:th="http://www.thymeleaf.org"
      xmlns:sec="http://www.thymeleaf.org/extras/spring-security">
<head th:replace="~{fragments :: head('Каталог')}"></head>
<body>
<header th:replace="~{fragments :: nav}"></header>

<main class="container">
    <h1>Каталог</h1>
    <div th:replace="~{fragments :: flash}"></div>

    <!-- GET-форма: текст поиска попадёт в адрес страницы — /?query=код -->
    <form th:action="@{/}" method="get" role="search">
        <input type="search" name="query" th:value="${query}" placeholder="Название или автор">
        <button type="submit">Найти</button>
    </form>

    <table>
        <thead>
        <tr><th>Название</th><th>Автор</th><th>Год</th><th>Свободно</th><th></th></tr>
        </thead>
        <tbody>
        <!-- th:each — цикл: строка таблицы для каждой книги на странице -->
        <tr th:each="book : ${books.content}">
            <td th:text="${book.title}">Чистый код</td>
            <td th:text="${book.author}">Роберт Мартин</td>
            <td th:text="${book.publishedYear} ?: '—'">2008</td>
            <td th:text="|${book.available} из ${book.totalCopies}|">1 из 2</td>
            <td>
                <div class="actions">
                    <form th:action="@{/books/{id}/borrow(id=${book.id})}" method="post">
                        <button type="submit" th:disabled="${book.available == 0}">Взять</button>
                    </form>
                    <a sec:authorize="hasRole('ADMIN')"
                       th:href="@{/admin/books/{id}/edit(id=${book.id})}">Изменить</a>
                </div>
            </td>
        </tr>
        <tr th:if="${books.empty}">
            <td colspan="5">Ничего не нашлось</td>
        </tr>
        </tbody>
    </table>

    <!-- Постраничная навигация. books — это Page: у него есть number, totalPages, hasNext()... -->
    <div th:if="${books.totalPages > 1}" class="pager">
        <a th:if="${books.hasPrevious()}"
           th:href="@{/(query=${query}, page=${books.number - 1})}">← Назад</a>
        <span th:text="|Страница ${books.number + 1} из ${books.totalPages}|">Страница 1 из 2</span>
        <a th:if="${books.hasNext()}"
           th:href="@{/(query=${query}, page=${books.number + 1})}">Вперёд →</a>
    </div>
</main>
</body>
</html>
```

Заметь: у каждой книги своя маленькая форма с одной кнопкой «Взять». Форма — единственный способ отправить из обычного HTML POST-запрос. Кнопка неактивна (`th:disabled`), если свободных экземпляров нет.

⌨️ **Набери руками `login.html`** ([готовый файл](code/src/main/resources/templates/login.html)). Самое важное в ней — форма:

```html
<!-- Spring Security после неудачного входа вернёт на /login?error, после выхода — на /login?logout -->
<p th:if="${param.error}" class="flash flash-error">Неверный email или пароль</p>
<p th:if="${param.logout}" class="flash flash-success">Вы вышли из аккаунта</p>
<p th:if="${param.registered}" class="flash flash-success">Готово! Теперь войдите со своим паролем</p>

<!-- POST /login обрабатывает сам Spring Security.
     Поля должны называться username и password — так он их ищет по умолчанию.
     Скрытое поле с CSRF-токеном th:action добавит сам. -->
<form th:action="@{/login}" method="post">
    <label>Email <input type="email" name="username" autocomplete="username" required autofocus></label>
    <label>Пароль <input type="password" name="password" autocomplete="current-password" required></label>
    <button type="submit">Войти</button>
</form>
```

⌨️ **Форма книги `admin/book-form.html`** — набери руками саму форму с `th:object`, `th:field` и `th:errors`, остальное можно скопировать ([готовый файл](code/src/main/resources/templates/admin/book-form.html)):

```html
<form th:action="${bookId == null} ? @{/admin/books} : @{/admin/books/{id}(id=${bookId})}"
      th:object="${form}" method="post" novalidate>

    <!-- Ошибки всей формы (например, нарушено бизнес-правило) -->
    <p th:each="err : ${#fields.globalErrors()}" class="flash flash-error" th:text="${err}">Ошибка</p>

    <label>
        Название
        <input type="text" th:field="*{title}"
               th:attr="aria-invalid=${#fields.hasErrors('title')} ? 'true'">
        <small th:if="${#fields.hasErrors('title')}" th:errors="*{title}">Укажите название</small>
    </label>

    <!-- ... так же поля author, publishedYear, totalCopies ... -->

    <button type="submit">Сохранить</button>
</form>
```

Одна форма служит и для создания, и для изменения: если `bookId` пустой — отправляем на `/admin/books`, иначе на `/admin/books/{id}`. `novalidate` отключает проверки браузера, чтобы ты увидела проверки сервера.

**Сверка рабочего дерева после шага 4** · ветка `lesson-08-web-pages`

```text
polka/
├── pom.xml                                              шаг 1
└── src/main/
    ├── java/dev/polka/config/SecurityConfig.java        шаг 2 · две цепочки
    └── resources/
        ├── application.yml                              шаг 3 · сессия
        ├── templates/
        │   ├── fragments.html                           шаг 4
        │   ├── catalog.html                             шаг 4
        │   ├── my-loans.html                            шаг 4
        │   ├── login.html                               шаг 4
        │   ├── register.html                            шаг 4
        │   ├── error.html                               шаг 4
        │   └── admin/
        │       ├── book-form.html                       шаг 4
        │       └── overdue.html                         шаг 4
        └── static/css/polka.css                         шаг 4
```

В IDEA папки `templates/` и `static/` должны быть соседями внутри `resources/`.

### Шаг 5. Контроллеры страниц

![Запрос страницы — выбран маршрут → Контроллер — вызывает сервис → Шаблон — получает модель.](../illustrations/08-web-pages/shag-5-kontrollery-stranits.svg)

Создай пакет `dev.polka.web` ([готовые файлы](code/src/main/java/dev/polka/web)).

⌨️ **Набери руками `CatalogController`:**

```java
@Controller
public class CatalogController {

    private static final int PAGE_SIZE = 5;

    private final BookService bookService;
    private final LoanService loanService;

    public CatalogController(BookService bookService, LoanService loanService) {
        this.bookService = bookService;
        this.loanService = loanService;
    }

    // GET /?query=код&page=0
    @GetMapping("/")
    public String catalog(@RequestParam(defaultValue = "") String query,
                          @RequestParam(defaultValue = "0") int page,
                          Model model) {
        model.addAttribute("books", bookService.search(query, page, PAGE_SIZE));
        model.addAttribute("query", query);
        return "catalog"; // → src/main/resources/templates/catalog.html
    }

    // Кнопка «Взять». После POST — редирект (Post/Redirect/Get), чтобы F5 не отправил форму повторно
    @PostMapping("/books/{id}/borrow")
    public String borrow(@PathVariable Long id,
                         @AuthenticationPrincipal CurrentUser me,
                         RedirectAttributes flash) {
        try {
            Loan loan = loanService.borrow(me.getId(), id);
            flash.addFlashAttribute("success",
                    "Книга «" + loan.getBook().getTitle() + "» теперь у вас на 14 дней");
        } catch (BusinessRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }
}
```

Сравни с `LoanApiController`: сервис тот же самый `loanService.borrow(...)`. Отличается только «упаковка» результата: в API — JSON с кодом 201 или 409, здесь — редирект и сообщение на странице. Ошибку правила мы ловим прямо в методе (`try/catch`) и превращаем в понятное сообщение для человека.

⌨️ **Набери руками `MyLoansController`** — по образцу каталога: `GET /my` кладёт в модель `loans` и `now` (для подсветки просроченных) и возвращает `"my-loans"`; `POST /loans/{id}/return` возвращает книгу и делает редирект на `/my`.

⌨️ **В `AdminController` набери руками создание книги** — это главный пример работы с формой:

```java
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final BookService bookService;
    private final LoanService loanService;
    private final Clock clock;

    public AdminController(BookService bookService, LoanService loanService, Clock clock) {
        this.bookService = bookService;
        this.loanService = loanService;
        this.clock = clock;
    }

    // Пустая форма новой книги
    @GetMapping("/books/new")
    public String newBookForm(Model model) {
        model.addAttribute("form", new BookForm());
        return "admin/book-form";
    }

    // Отправка формы новой книги.
    // @Valid проверит поля, а результат попадёт в BindingResult (он должен идти сразу после формы)
    @PostMapping("/books")
    public String createBook(@Valid @ModelAttribute("form") BookForm form,
                             BindingResult bindingResult,
                             RedirectAttributes flash) {
        if (bindingResult.hasErrors()) {
            return "admin/book-form"; // та же форма, уже с ошибками и введёнными данными
        }
        Book book = bookService.create(
                form.getTitle(), form.getAuthor(), form.getPublishedYear(), form.getTotalCopies());
        flash.addFlashAttribute("success", "Книга «" + book.getTitle() + "» добавлена");
        return "redirect:/";
    }

    // ... изменение, удаление, должники
}
```

📋 **Остальные методы `AdminController` можно скопировать.** В изменении книги есть приём, который стоит понять: ошибку бизнес-правила («нельзя оставить экземпляров меньше, чем выдано») показываем как ошибку всей формы — `bindingResult.reject("businessRule", e.getMessage())`. В шаблоне она выводится через `#fields.globalErrors()`.

⌨️ **Набери руками `AuthController`** — страницы входа и регистрации:

```java
@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    // Сам вход (POST /login) и выход (POST /logout) обрабатывает Spring Security
    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("form", new RegisterForm());
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return "register";
        }
        try {
            userService.register(form.getEmail(), form.getName(), form.getPassword());
        } catch (BusinessRuleException e) {
            bindingResult.rejectValue("email", "taken", e.getMessage()); // ошибка у поля email
            return "register";
        }
        return "redirect:/login?registered";
    }
}
```

📋 **Можно скопировать:** формы `BookForm` и `RegisterForm` (поля с аннотациями валидации, геттеры и сеттеры) и `WebErrorHandler` (превращает `NotFoundException` и `ForbiddenException` на страницах в `error.html` с кодами 404 и 403).

### Шаг 6. Пробуем в браузере

![Страница «Мои книги» со сроками возврата и кнопками для возврата книг](../09-github/code/docs/screenshots/my-loans.png)

Сценарий ниже рассчитан на свежую базу: у Анны на руках две книги. После проверок урока 07 у неё уже три, поэтому пересоздай базу: останови приложение → `docker compose down -v` → `docker compose up -d`.

Запусти приложение и открой http://localhost:8080. Тебя перебросит на `/login`: страницы доступны только вошедшим.

1. **Войди как Анна** (`anna@polka.dev` / `password`). Откроется каталог. Ссылок «Добавить книгу» и «Изменить» нет — Анна не администратор. В адресе может мелькнуть `/?continue` — это служебная метка Spring Security «вернуть туда, куда шёл до входа», так и должно быть.
2. **Возьми книгу** — сверху появится зелёное сообщение. Нажми F5: сообщение пропало (flash живёт один показ), вторая книга не взялась (спасибо PRG).
3. **Возьми ещё** — у Анны уже 3 книги, появится красное «На руках уже 3 книги — сначала верните одну». Это то же правило из `LoanService`, что и в API.
4. **Открой «Мои книги»** — просроченная книга подсвечена. Верни одну, только не «Чистый код»: он пригодится в пункте 9.

   ![Мои книги](../09-github/code/docs/screenshots/my-loans.png)

5. **Открой http://localhost:8080/admin/overdue вручную.** Ссылки на странице нет, но адрес набрать можно. Получишь страницу **403 «Доступ запрещён»**: защиту даёт `SecurityConfig`, а не спрятанная ссылка.
6. **Посмотри исходный код** любой страницы с кнопками (`Ctrl+U`) и найди `<input type="hidden" name="_csrf" ...>` — это CSRF-токен, который добавил `th:action`.
7. **Выйди** (кнопка «Выйти» в шапке) и **войди как администратор** (`admin@polka.dev` / `password`). Появились ссылки «Добавить книгу», «Просрочки» и «Изменить».
8. **Добавь книгу с пустым названием и нулём экземпляров** — под полями появятся ошибки, а введённый автор не пропадёт.
9. **Открой «Изменить» у «Чистого кода»** (оба экземпляра на руках — у Анны и у Бориса) и поставь 1 экземпляр. Появится ошибка всей формы «Сейчас на руках 2 экз. этой книги — нельзя оставить меньше».
10. **Попробуй удалить «Рефакторинг»** (он у Веры) — «удалить её нельзя».
11. **Открой «Просрочки»** и нажми «Отметить возврат» — администратор возвращает книгу за читателя.
12. **Открой http://localhost:8080/admin/books/999/edit** — страница 404 «Книга с id 999 не найдена».
13. Выйди и **зарегистрируйся** через «Зарегистрируйтесь» на странице входа, затем войди новым пользователем.

И проверь, что API не сломалось: у приложения теперь две цепочки безопасности, и важно, что вторая не помешала первой.

- **Postman:** запрос «Кто я?» из папки «2. Анна (USER)» коллекции урока 07 → **Send** → `200 OK` и данные Анны. Можно прогнать и всю коллекцию, но сначала снова пересоздай базу: страницы только что поменяли данные.
- **curl:** `curl -s -u anna@polka.dev:password http://localhost:8080/api/auth/me` → `{"id":2,"email":"anna@polka.dev","name":"Анна","role":"USER"}`.

API по-прежнему работает по HTTP Basic, без сессий и без CSRF-токенов. Заметь: ни Postman, ни curl не получили от API cookie `JSESSIONID` — сессии бывают только у страниц.

### Шаг 7. Тест для страниц

![Гость — запрос страницы /my → 302 Found — перенаправление → Location — адрес оканчивается на /login.](../illustrations/08-web-pages/shag-7-test-dlya-stranits.svg)

Добавь в `LibraryFlowTest` проверку, что страницы закрыты для анонимов. ⌨️ **Набери руками** ([готовый файл](code/src/test/java/dev/polka/LibraryFlowTest.java)):

```java
@Test
void pagesRedirectAnonymousVisitorToLogin() {
    client.get().uri("/my")
            .exchange()
            .expectStatus().isFound() // 302 — перенаправление
            .expectHeader().value(HttpHeaders.LOCATION, location -> assertThat(location).endsWith("/login"));
}
```

Запусти все тесты: `./mvnw test` — всё зелёное.

**Сверка рабочего дерева после шага 7** · ветка `lesson-08-web-pages`

```text
polka/
└── src/
    ├── main/java/dev/polka/web/
    │   ├── CatalogController.java                       шаг 5
    │   ├── MyLoansController.java                       шаг 5
    │   ├── AdminController.java                         шаг 5
    │   ├── AuthController.java                          шаг 5
    │   ├── WebErrorHandler.java                         шаг 5
    │   ├── BookForm.java                                шаг 5
    │   └── RegisterForm.java                            шаг 5
    └── test/java/dev/polka/LibraryFlowTest.java         шаг 7 · проверка редиректа
```

Контроллеры страниц лежат в `web/`, контроллеры JSON из урока 05 — в соседнем `api/`. На шаге 6 результат виден в браузере.

---

## Проверь себя

![Вход — открылся каталог. Форма — ошибки возле полей. Читатель — 403 на странице админа.](../illustrations/08-web-pages/prover-sebya.svg)

- [ ] Без входа любая страница перебрасывает на `/login`, после входа открывается каталог.
- [ ] Лимит в 3 книги работает и на странице, и в API — это одно правило из `LoanService`.
- [ ] Читатель получает 403 на `/admin/...`, даже если набрал адрес вручную.
- [ ] В формах есть скрытое поле `_csrf`.
- [ ] Ошибки валидации показываются у полей, введённые данные не пропадают.

## Сверься с готовым кодом

![Симптом — найти шаг урока → Папка code — открыть файл из этого шага → Сравнение — проверить разницу в поведении.](../illustrations/shared/sver-sya-s-gotovym-kodom.svg)

[code/](code/) — полностью рабочий проект урока. Сравнить со своим в IDEA: **Compare Directories** (`Ctrl+D`).

## Частые ошибки

![403 на POST — проверь CSRF-токен. Ошибка шаблона — сверь имя модели. Нет стилей — проверь путь CSS.](../illustrations/08-web-pages/chastye-oshibki.svg)

| Симптом | Причина | Что делать |
|---|---|---|
| `Error resolving template [catalog]` | Шаблон не в `src/main/resources/templates` или опечатка в имени | Имя шаблона = путь внутри `templates` без `.html` |
| 403 при отправке любой формы | Форма без CSRF-токена: написан `action` вместо `th:action` | Используй `th:action="@{...}"` |
| После входа снова страница входа | Поля формы названы не `username` и `password` | Так их ищет Spring Security по умолчанию |
| `Neither BindingResult nor plain target object for bean name 'form'` | В модели нет объекта формы | `model.addAttribute("form", new BookForm())` в GET-методе |
| Ошибка валидации даёт 400 вместо формы с ошибками | `BindingResult` стоит не сразу после проверяемого объекта | Порядок параметров: `@Valid ... form, BindingResult bindingResult` |
| API стал требовать форму входа | Цепочка API не отделена `securityMatcher("/api/**")` или нет `@Order(1)` | Сверь `SecurityConfig` с шагом 2 |
| В адресе появляется `;jsessionid=...` | Нет настройки `tracking-modes: cookie` | Шаг 3 |

## Сохрани работу

![Ветка урока — сохранить коммиты → Pull request — проверить и слить → Локальная main — забрать изменения.](../illustrations/shared/sokhrani-rabotu.svg)

```bash
git add .  # подготовить изменения в корне проекта и его подпапках
# Сохранить подготовленные правки в локальной истории с сообщением после -m.
git commit -m "Веб-страницы на Thymeleaf: каталог, мои книги, админка; вход через форму, CSRF, две цепочки безопасности"
git push -u origin lesson-08-web-pages  # отправить ветку на GitHub и связать её с удалённой веткой
```

Открой pull request и слей его в `main`. Запиши в `NOTES.md` про MVC, Thymeleaf, PRG и CSRF.

## Как рассказать на собеседовании

![Одна выдача — правило в LoanService. REST API — клиент получает JSON. Страница — читатель видит HTML.](../illustrations/08-web-pages/kak-rasskazat-na-sobesedovanii.svg)

> «Кроме REST API, у „Полки“ есть веб-интерфейс на Spring MVC и Thymeleaf с серверным рендерингом. Страницы и API используют одни и те же сервисы, поэтому бизнес-правила написаны один раз. В Spring Security две цепочки фильтров: для API — HTTP Basic без сессий и без CSRF, для страниц — вход через форму, сессия в cookie и включённая CSRF-защита. После отправки форм использую паттерн Post/Redirect/Get, чтобы обновление страницы не отправляло форму повторно. Ошибки валидации показываются у полей формы.»

**В резюме:** Spring MVC (MVC, формы, валидация), Thymeleaf, Spring Security (form login, сессии, CSRF).

---

## Топ-10 вопросов с собеседований

![Модель — данные. Представление — HTML. Контроллер — выбор модели и вида.](../illustrations/08-web-pages/top-10-voprosov-s-sobesedovaniy.svg)

<details><summary>1. Что такое MVC?</summary>

![Controller — обрабатывает GET → Model — содержит данные → View — строит страницу.](../illustrations/08-web-pages/2-pattern-mvc.svg)

Паттерн разделения веб-приложения на три роли: Model — данные для показа, View — шаблон представления, Controller — принимает запрос, вызывает бизнес-логику, заполняет модель и выбирает представление. В Spring контроллер кладёт данные в `Model` и возвращает имя шаблона.
</details>

<details><summary>2. Чем @Controller отличается от @RestController?</summary>

![@Controller — имя шаблона для MVC. @RestController — данные в теле ответа.](../illustrations/08-web-pages/3-controller-i-restcontroller.svg)

Метод `@Controller` возвращает имя шаблона, из которого собирается HTML. `@RestController` = `@Controller` + `@ResponseBody`: результат метода сразу становится телом ответа (объект → JSON).
</details>

<details><summary>3. Чем серверный рендеринг отличается от SPA?</summary>

![Серверный HTML — браузер получает страницу. Клиентский рендеринг — браузер собирает её из данных.](../illustrations/08-web-pages/1-kak-sayt-poluchaet-html-server-ili-brauzer.svg)

При серверном рендеринге (Thymeleaf, JSP) сервер собирает готовый HTML и отдаёт его браузеру. В SPA (React, Vue, Angular) сервер отдаёт только данные через API, а страницу рисует JavaScript в браузере. Серверный рендеринг проще и не требует отдельного фронтенда, SPA даёт более интерактивный интерфейс.
</details>

<details><summary>4. Что такое паттерн Post/Redirect/Get и зачем он нужен?</summary>

![Браузер и Контроллер страниц. POST · отправить форму → 302 · новый адрес в Location → GET · открыть страницу → 200 · HTML с результатом.](../illustrations/08-web-pages/6-post-redirect-get-i-flash-soobshcheniya.svg)

После обработки POST-запроса сервер отвечает редиректом (302), и браузер загружает страницу GET-запросом. Иначе обновление страницы (F5) повторно отправит форму — например, создаст дубль. Сообщения об успехе передают через flash-атрибуты, которые переживают один редирект.
</details>

<details><summary>5. Как в Spring обрабатывается отправка HTML-формы и её проверка?</summary>

![Поля HTML — названия и значения → BookForm — привязка данных → BindingResult — ошибки по полям.](../illustrations/08-web-pages/5-formy-i-privyazka-dannykh.svg)

Поля формы привязываются к объекту через `@ModelAttribute` (по именам полей и сеттерам), `@Valid` запускает Bean Validation, результат попадает в `BindingResult`, который должен идти сразу после объекта. Если есть ошибки — возвращают тот же шаблон, и Thymeleaf показывает их у полей через `th:errors`.
</details>

<details><summary>6. Как работает вход через форму в Spring Security?</summary>

![Форма входа — логин и пароль → Сессия — сервер запомнил вход → Cookie — браузер возвращает JSESSIONID.](../illustrations/08-web-pages/7-vkhod-cherez-formu-sessiya-i-cookie.svg)

Неаутентифицированного пользователя перенаправляют на страницу входа. Форма отправляет `POST /login` с полями `username` и `password`; его обрабатывает сам Spring Security: проверяет пароль, создаёт сессию, а браузер получает cookie `JSESSIONID`. Дальнейшие запросы узнаются по этой cookie. Выход — `POST /logout`.
</details>

<details><summary>7. Что такое сессия и cookie?</summary>

![Форма входа — логин и пароль → Сессия — сервер запомнил вход → Cookie — браузер возвращает JSESSIONID.](../illustrations/08-web-pages/7-vkhod-cherez-formu-sessiya-i-cookie.svg)

Cookie — небольшие данные, которые сервер просит браузер хранить и присылать с каждым запросом к этому сайту. Сессия — данные о пользователе на стороне сервера; браузер хранит только её идентификатор в cookie `JSESSIONID`. Так сервер узнаёт пользователя между запросами.
</details>

<details><summary>8. Зачем в формах CSRF-токен? Почему для API его не было?</summary>

![Thymeleaf — скрытое поле формы → POST — данные и токен → Фильтр CSRF — сверка токена.](../illustrations/08-web-pages/9-csrf-na-stranitsakh-teper-vklyuchen.svg)

При входе через сессию браузер сам прикладывает cookie к любому запросу на сайт, в том числе к подделанному с чужой страницы. CSRF-токен — секрет в каждой форме, который чужой сайт не знает, поэтому подделка отклоняется. У API без сессий учётные данные передаются явно в заголовке, и браузер сам их не приложит, поэтому защита не нужна.
</details>

<details><summary>9. Можно ли в одном приложении по-разному защитить API и страницы?</summary>

![Входящий путь — выбор цепочки. /api/** — HTTP Basic. Страницы — форма и сессия.](../illustrations/08-web-pages/8-dve-tsepochki-bezopasnosti-v-odnom-prilozhenii.svg)

Да, объявив несколько бинов `SecurityFilterChain`. Каждой цепочке задают `securityMatcher` (например, `/api/**`) и порядок через `@Order`; запрос обрабатывает первая подходящая цепочка. В «Полке» API работает на HTTP Basic без сессий, страницы — на форме входа с сессией и CSRF.
</details>

<details><summary>10. Достаточно ли спрятать кнопку от пользователя без прав?</summary>

![Шаблон — учитывает роль для кнопки. Сервер — проверяет право на запрос.](../illustrations/08-web-pages/10-pokazat-ili-spryatat-knopku-eshche-ne-bezopasnost.svg)

Нет. Скрытие элементов в шаблоне (`sec:authorize`) — только удобство интерфейса: адрес всё равно можно набрать вручную или отправить запрос в обход страницы. Настоящая защита — проверки на сервере: правила в `SecurityFilterChain` (`/admin/** → hasRole("ADMIN")`) и проверки в сервисах.
</details>

---

Дальше: [Урок 09. GitHub-витрина](../09-github/LESSON.md)
