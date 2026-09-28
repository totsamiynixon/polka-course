# Урок 03. Первое приложение на Spring Boot

> **Зачем для собеседования:** Spring есть во всех Java-вакансиях. Вопросы про IoC, внедрение зависимостей, бины, аннотации и Maven задают на любом собеседовании. Здесь же разберём, что такое J2EE (Jakarta EE), сервлеты и Tomcat: в вакансиях это встречается как «понимание J2EE».
> **Время:** 2–3 часа.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

- Создадим проект на start.spring.io и разберём, из чего он состоит.
- Запустим приложение и напишем первый контроллер.
- Разберёмся с бинами и внедрением зависимостей на живом примере и специально сломаем приложение.
- Прочитаем настройку из `application.yml`.
- Соберём приложение в один jar-файл и запустим без IDEA.

---

## Часть 1. Теория

> Минут 30 чтения.

### 1. Spring и Spring Boot

**Spring** — самый популярный фреймворк для Java-бэкенда. В его сердце — **IoC-контейнер**: «фабрика», которая сама создаёт объекты приложения и связывает их друг с другом. Вокруг — модули на все случаи: веб (Spring MVC), работа с базой (Spring Data), безопасность (Spring Security) и т. д.

**Spring Boot** — надстройка, которая избавляет от ручной настройки Spring:

- **Стартеры** — готовые наборы зависимостей. Подключила `spring-boot-starter-webmvc` — получила веб-фреймворк, JSON и сервер Tomcat нужных, совместимых друг с другом версий.
- **Автоконфигурация** — Spring Boot смотрит, какие библиотеки лежат в проекте, и сам настраивает их с разумными значениями по умолчанию. Есть драйвер PostgreSQL и настройки подключения — создаст пул соединений. Есть Spring Security — закроет все адреса паролем.
- **Встроенный сервер** — Tomcat уже внутри приложения. Запустила `main` — и сайт работает, ничего отдельно устанавливать не нужно.

Коротко для собеседования: *Spring — это фреймворк и IoC-контейнер, Spring Boot — способ быстро собрать Spring-приложение без ручной настройки.*

### 2. Maven

**Maven** — инструмент сборки: скачивает библиотеки, компилирует код, запускает тесты и собирает jar. Всё описано в файле `pom.xml`:

```xml
<parent>                                              <!-- берём настройки и версии у Spring Boot -->
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.1.1</version>
</parent>

<groupId>dev.polka</groupId>                          <!-- «координаты» нашего проекта -->
<artifactId>polka</artifactId>
<version>0.0.1-SNAPSHOT</version>

<dependencies>
    <dependency>                                      <!-- библиотека, которая нам нужна -->
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
</dependencies>
```

- **Координаты** `groupId:artifactId:version` однозначно определяют любую библиотеку в мире Maven.
- Версии стартеров не пишем: их задаёт родительский pom Spring Boot, поэтому все библиотеки совместимы между собой.
- **Транзитивные зависимости:** подключила одну библиотеку — Maven сам скачает и те, от которых она зависит.
- **Scope** — когда нужна зависимость: `compile` (по умолчанию, везде), `runtime` (только при запуске, например драйвер БД), `test` (только в тестах), `provided` (даст среда выполнения).
- **Фазы сборки** идут по порядку: `validate → compile → test → package → verify → install → deploy`. Команда `mvn package` выполнит все фазы до `package` включительно, в том числе тесты.
- **Maven Wrapper** (`mvnw` / `mvnw.cmd`) — скрипт, который сам скачает нужную версию Maven. Ставить Maven в систему не надо: вместо `mvn` пишем `./mvnw`.
- **Gradle** — главный конкурент Maven: вместо XML скрипт на Kotlin или Groovy, обычно быстрее собирает. В вакансиях встречаются оба.

Структура папок у всех Maven-проектов одинаковая:

```
src/main/java        — код
src/main/resources   — настройки, SQL-миграции, HTML-шаблоны
src/test/java        — тесты
target/              — результат сборки (не коммитим)
```

### 3. Бины, IoC и внедрение зависимостей

Представь, что каждый класс сам создаёт всё, что ему нужно:

```java
public class HelloController {
    private final GreetingService greetingService = new GreetingService("Привет, %s!");
}
```

Проблемы: контроллер жёстко привязан к конкретному классу и знает, как его настраивать; в тесте не подменишь сервис заглушкой; если сервис нужен в десяти местах, будет десять копий.

**IoC (Inversion of Control, инверсия управления)** — отдаём создание объектов «наверх», контейнеру Spring. Класс только **заявляет**, что ему нужно:

```java
@RestController
public class HelloController {
    private final GreetingService greetingService;

    public HelloController(GreetingService greetingService) {   // «мне нужен GreetingService»
        this.greetingService = greetingService;
    }
}
```

**DI (Dependency Injection, внедрение зависимостей)** — способ, которым контейнер отдаёт зависимости: при создании контроллера Spring сам передаст в конструктор готовый `GreetingService`.

**Бин** — объект, которым управляет Spring: создаёт его, связывает с другими, хранит. Объявить бин можно двумя способами:

1. Повесить на класс аннотацию-«стереотип»: `@Component` (общий случай), `@Service` (бизнес-логика), `@Repository` (работа с базой), `@Controller` / `@RestController` (обработка запросов). По смыслу они одинаковые, различаются назначением, а `@Repository` дополнительно переводит ошибки базы в исключения Spring.
2. Написать метод с `@Bean` в классе с `@Configuration` — когда класс не твой (например, `Clock` из JDK) или его нужно настроить вручную.

**Три способа внедрения:**

| Способ | Пример | Оценка |
|---|---|---|
| Через конструктор | `public HelloController(GreetingService s)` | ✅ Лучший: поле `final`, зависимости видны сразу, класс легко создать в тесте без Spring |
| Через поле | `@Autowired private GreetingService s;` | ❌ Скрывает зависимости, в тесте без Spring не заполнить |
| Через сеттер | `@Autowired void setService(...)` | Для необязательных зависимостей, встречается редко |

Если конструктор у класса один, `@Autowired` писать не нужно: Spring сам поймёт.

**Scope (область жизни) бина:** по умолчанию бин — **singleton**: один объект на всё приложение. Поэтому в бинах нельзя хранить состояние конкретного пользователя в полях: все запросы делят один объект. Есть и другие scope: `prototype` (новый объект на каждый запрос бина), `request` и `session` (на HTTP-запрос или сессию).

### 4. Как стартует приложение

```java
@SpringBootApplication
public class PolkaApplication {
    public static void main(String[] args) {
        SpringApplication.run(PolkaApplication.class, args);
    }
}
```

`@SpringBootApplication` объединяет три аннотации:

- `@Configuration` — этот класс может объявлять бины;
- `@EnableAutoConfiguration` — включить автоконфигурацию Spring Boot;
- `@ComponentScan` — найти все классы с `@Component`, `@Service` и т. д. **в пакете `dev.polka` и его подпакетах**.

Отсюда важное правило: **все классы должны лежать в пакете главного класса или глубже.** Класс в пакете `other` Spring просто не увидит (в практике проверим).

### 5. Как обрабатывается HTTP-запрос

```
браузер ──HTTP──▶ Tomcat ──▶ DispatcherServlet ──▶ нужный метод контроллера
                                   │                         │
браузер ◀─HTTP─── Tomcat ◀── JSON (Jackson) ◀────────── результат метода
```

- **Tomcat** — контейнер сервлетов (веб-сервер для Java): принимает HTTP-запросы по сети. В Spring Boot он встроен в приложение.
- **Сервлет** — Java-класс, который обрабатывает HTTP-запросы. Это базовая технология Java-веба ещё со времён J2EE.
- **DispatcherServlet** — единственный сервлет Spring MVC, «диспетчер»: получает все запросы и по адресу и методу (`GET /hello`) находит нужный метод контроллера.
- **Jackson** превращает то, что вернул метод, в JSON.

### 6. J2EE, Java EE, Jakarta EE — при чём тут Spring

**Jakarta EE** (раньше Java EE, ещё раньше J2EE) — набор стандартов (спецификаций) для серверных Java-приложений. Главные:

| Спецификация | Что описывает | Где у нас |
|---|---|---|
| Servlet | Обработка HTTP-запросов | Tomcat, DispatcherServlet |
| JPA | Работа с базой через объекты | Hibernate (урок 04) |
| Bean Validation | Проверка данных аннотациями | `@NotBlank`, `@Min` (урок 05) |
| JAX-RS / JAX-WS | REST- и SOAP-сервисы | у нас вместо них Spring MVC |

Раньше приложения на Java EE разворачивали на тяжёлых серверах приложений (WebLogic, WildFly), которые реализовывали все эти стандарты. Spring появился как более лёгкая альтернатива, а сейчас сам использует часть стандартов: видишь в коде пакет `jakarta.*` — это Jakarta EE. Если на собеседовании спросят про J2EE, ответ такой: «это набор спецификаций серверной Java; в своём проекте я пользовалась Servlet (через встроенный Tomcat), JPA и Bean Validation — Spring Boot построен поверх них».

### 7. Настройки: application.yml

Настройки приложения лежат в `src/main/resources/application.yml` (или `application.properties`, это тот же смысл в другом формате):

```yaml
server:
  port: 8080
polka:
  greeting: "Привет, %s! Добро пожаловать на Полку."
```

Прочитать настройку в коде — `@Value("${polka.greeting}")`. Для группы настроек удобнее класс с `@ConfigurationProperties`.

Любую настройку можно переопределить, не трогая файл: переменной окружения `SERVER_PORT=8081` или аргументом `--server.port=8081`. **Профили** (`application-dev.yml`, `application-prod.yml`) позволяют держать разные настройки для разных окружений; нужный включают через `spring.profiles.active`.

### 8. JSON

Если метод `@RestController` возвращает объект, Spring превращает его в JSON. Удобнее всего возвращать **record** — короткую запись неизменяемого класса:

```java
public record Greeting(String text, LocalDateTime createdAt) {}
// → {"text": "Привет, Анна! ...", "createdAt": "2026-09-28T12:21:11.93"}
```

---

## Часть 2. Практика

### Шаг 0. Ветка под урок

```bash
git switch main && git pull
git switch -c lesson-03-spring-boot
```

### Шаг 1. Генерируем проект

Открой https://start.spring.io и заполни:

| Поле | Значение |
|---|---|
| Project | **Maven** |
| Language | **Java** |
| Spring Boot | версия по умолчанию (без пометок SNAPSHOT и M), у меня 4.1.1 |
| Group | `dev.polka` |
| Artifact / Name | `polka` |
| Package name | `dev.polka` |
| Packaging | **Jar** |
| Configuration (если есть такое поле) | **YAML** |
| Java | **21** |
| Dependencies → ADD | **Spring Web** |

Нажми **GENERATE** — скачается `polka.zip`. Внутри папка `polka/`. Скопируй **её содержимое** в корень своего репозитория, туда, где уже лежат `README.md`, `NOTES.md`, `docker-compose.yml` и `sql/`. На вопрос о замене `.gitignore` соглашайся: в нём уже есть всё нужное. Только допиши в конец строку `.env`, как было у тебя.

Файл `HELP.md` удали: это справка от генератора.

Открой проект в IDEA (**File → Open** → папка репозитория). IDEA увидит `pom.xml` и начнёт скачивать библиотеки. Дождись, пока внизу пропадёт полоса загрузки: первый раз это займёт пару минут.

> В `pom.xml` генератор оставляет пустые блоки `<url/>`, `<licenses>`, `<developers>`, `<scm>`. Их можно удалить, так чище. Сравни с [code/pom.xml](code/pom.xml).

### Шаг 2. Экскурсия по проекту

```
polka/
├── pom.xml                        описание проекта и зависимостей
├── mvnw, mvnw.cmd, .mvn/          Maven Wrapper
└── src/
    ├── main/java/dev/polka/
    │   └── PolkaApplication.java  точка входа: main + @SpringBootApplication
    ├── main/resources/
    │   └── application.properties настройки (переименуем в .yml)
    └── test/java/dev/polka/
        └── PolkaApplicationTests.java  тест «приложение поднимается»
```

Если генератор создал `application.properties`, переименуй его в `application.yml` (правый клик → **Refactor → Rename**) и замени содержимое.

📋 **Можно скопировать:**

```yaml
spring:
  application:
    name: polka
```

### Шаг 3. Запуск

Открой `PolkaApplication.java` и нажми зелёный треугольник рядом с `main`. Или из терминала:

```bash
./mvnw spring-boot:run
```

В логе найди строки:

```
Tomcat started on port 8080 (http) with context path '/'
Started PolkaApplication in 1.669 seconds
```

Открой http://localhost:8080 — увидишь **Whitelabel Error Page** с кодом 404. Это нормально: сервер работает, просто на адрес `/` пока ничего не отвечает. Останови приложение (красный квадрат в IDEA или `Ctrl+C` в терминале).

### Шаг 4. Первый контроллер и сервис

Создай пакет `dev.polka.hello` (правый клик по `dev.polka` → **New → Package**) и в нём три класса. Готовые файлы — в [code/src/main/java/dev/polka/hello](code/src/main/java/dev/polka/hello).

⌨️ **Набери руками все три класса.** Аннотации `@Service`, `@RestController`, `@GetMapping`, `@RequestParam` и внедрение через конструктор ты будешь писать в каждом следующем уроке. Импорты IDEA подставит сама: `Alt+Enter` на красном слове.

`GreetingService.java` — бин с бизнес-логикой:

```java
@Service
public class GreetingService {

    private final String template;

    // @Value достаёт значение из application.yml: ключ polka.greeting
    public GreetingService(@Value("${polka.greeting}") String template) {
        this.template = template;
    }

    public String greet(String name) {
        return template.formatted(name);
    }
}
```

`Greeting.java` — ответ в формате JSON:

```java
public record Greeting(String text, LocalDateTime createdAt) {
}
```

`HelloController.java` — принимает HTTP-запросы:

```java
@RestController
public class HelloController {

    private final GreetingService greetingService;

    // Внедрение через конструктор: Spring сам передаст сюда бин GreetingService
    public HelloController(GreetingService greetingService) {
        this.greetingService = greetingService;
    }

    // GET http://localhost:8080/hello?name=Анна  →  обычный текст
    @GetMapping("/hello")
    public String hello(@RequestParam(defaultValue = "мир") String name) {
        return greetingService.greet(name);
    }

    // GET http://localhost:8080/hello/json?name=Анна  →  JSON
    @GetMapping("/hello/json")
    public Greeting helloJson(@RequestParam(defaultValue = "мир") String name) {
        return new Greeting(greetingService.greet(name), LocalDateTime.now());
    }
}
```

И добавь шаблон приветствия в `application.yml` (📋 можно скопировать):

```yaml
spring:
  application:
    name: polka

server:
  port: 8080   # порт по умолчанию; поменяй на 8081, если 8080 занят

# Наши собственные настройки. Имя «polka» придумали мы сами.
polka:
  greeting: "Привет, %s! Добро пожаловать на Полку."
```

Запусти приложение и открой в браузере:

- http://localhost:8080/hello → `Привет, мир! Добро пожаловать на Полку.`
- http://localhost:8080/hello?name=Анна → `Привет, Анна! Добро пожаловать на Полку.`
- http://localhost:8080/hello/json?name=Анна → `{"text":"Привет, Анна! Добро пожаловать на Полку.","createdAt":"2026-09-28T12:21:11.930461523"}`

Обрати внимание: мы нигде не пишем `new GreetingService(...)` и `new HelloController(...)`. Всё создаёт и связывает Spring.

### Шаг 5. Ломаем специально

Хороший способ понять, как работает Spring, — посмотреть, как он ломается. Читать такие ошибки придётся постоянно.

**Эксперимент 1. Забыть `@Service`.** Закомментируй аннотацию над `GreetingService` и запусти:

```
***************************
APPLICATION FAILED TO START
***************************

Description:

Parameter 0 of constructor in dev.polka.hello.HelloController required a bean of type
'dev.polka.hello.GreetingService' that could not be found.

Action:

Consider defining a bean of type 'dev.polka.hello.GreetingService' in your configuration.
```

Spring честно пишет: контроллеру нужен бин `GreetingService`, а такого бина нет. Верни аннотацию.

**Эксперимент 2. Поменять порт.** Запусти приложение два раза подряд, не останавливая первое. Второе упадёт с ошибкой `Port 8080 was already in use`. Поменяй `server.port` в `application.yml` на `8081` — и второе поднимется на новом порту. Верни `8080`.

**Эксперимент 3. Класс вне пакета `dev.polka`.** Если переложить `GreetingService` в пакет `other` (не внутри `dev.polka`), приложение упадёт с той же ошибкой, что в эксперименте 1: `@ComponentScan` ищет классы только в пакете главного класса и глубже. Можно не повторять — просто запомни.

### Шаг 6. Сборка в jar

Останови приложение и собери его:

```bash
./mvnw package
```

Maven скомпилирует код, прогонит тест `PolkaApplicationTests` и соберёт `target/polka-0.0.1-SNAPSHOT.jar`. Запусти его без IDEA:

```bash
java -jar target/polka-0.0.1-SNAPSHOT.jar
```

Это «толстый» jar (fat jar): внутри твой код, все библиотеки и Tomcat. Чтобы запустить приложение на любом сервере, нужна только Java. Останови его `Ctrl+C`.

---

## Проверь себя

- [ ] `/hello?name=Анна` отвечает текстом, `/hello/json` — JSON.
- [ ] Ты видела ошибку `required a bean of type ... that could not be found` и понимаешь, почему она возникла.
- [ ] `./mvnw package` собирает jar, а `java -jar` его запускает.

## Сверься с готовым кодом

Готовый проект — [code/](code/). Сравнить со своим в IDEA: выдели свою папку `src` и папку `03-spring-boot/code/src` → правый клик → **Compare Directories** (`Ctrl+D`). Запустить готовый проект: открой папку `code` в IDEA как отдельный проект и нажми ▶ у `PolkaApplication`.

## Частые ошибки

| Симптом | Причина | Что делать |
|---|---|---|
| `Web server failed to start. Port 8080 was already in use.` | Приложение уже запущено (или порт занят другой программой) | Останови старый запуск или поменяй `server.port` |
| `./mvnw: Permission denied` | У скрипта нет флага «исполняемый» | `chmod +x mvnw` |
| `The JAVA_HOME environment variable is not defined correctly` | Не задана переменная JAVA_HOME | Урок 00, шаг 2: переустанови Temurin с *Set JAVA_HOME* и открой новый терминал |
| IDEA подчёркивает все аннотации красным | Не загрузился Maven-проект | Правый клик по `pom.xml` → **Maven → Reload project** |
| Вместо кириллицы в ответе `????` | Файл сохранён не в UTF-8 | В IDEA: **Settings → Editor → File Encodings** → везде UTF-8 |
| `Could not resolve placeholder 'polka.greeting'` | Нет настройки в `application.yml` или опечатка в отступах YAML | Проверь, что `greeting` сдвинут на 2 пробела под `polka:` |

## Сохрани работу

```bash
git add .
git status            # проверь: нет папок target/ и .idea/
git commit -m "Каркас приложения на Spring Boot: первый контроллер и сервис"
git push -u origin lesson-03-spring-boot
```

Открой pull request и слей его в `main`.

Запиши в `NOTES.md` три строки про Spring Boot и Maven.

## Как рассказать на собеседовании

> «Проект собран на Spring Boot 4 и Java 21, сборка — Maven. Всеми объектами приложения управляет IoC-контейнер Spring. Зависимости я внедряю через конструктор, а не через `@Autowired` на поле: так поля финальные, а класс легко протестировать без Spring. Настройки лежат в `application.yml`, и их можно переопределить переменными окружения. Приложение собирается в один jar со встроенным Tomcat.»

**В резюме:** Java 21, Spring Boot (IoC/DI, Spring MVC), Maven.

---

## Топ-10 вопросов с собеседований

<details><summary>1. Что такое Spring и чем Spring Boot отличается от Spring?</summary>

Spring — фреймворк, в основе которого IoC-контейнер, плюс модули для веба, работы с данными, безопасности. Spring Boot — надстройка над Spring: стартеры (готовые наборы зависимостей), автоконфигурация (настройка по умолчанию на основе того, что лежит в проекте) и встроенный сервер. С ним приложение запускается из `main` без ручной настройки.
</details>

<details><summary>2. Что такое IoC и DI?</summary>

IoC (инверсия управления) — объекты не создают свои зависимости сами, это делает контейнер. DI (внедрение зависимостей) — способ реализации IoC: контейнер передаёт зависимости в конструктор, поле или сеттер. Плюсы: слабая связанность, легко подменить реализацию и протестировать класс.
</details>

<details><summary>3. Что такое бин и как его объявить?</summary>

Бин — объект, которым управляет Spring-контейнер. Объявить: аннотацией `@Component` или её разновидностями (`@Service`, `@Repository`, `@Controller`) на классе, либо методом с `@Bean` в классе с `@Configuration` — для чужих классов или ручной настройки.
</details>

<details><summary>4. Какие способы внедрения зависимостей бывают и какой лучше?</summary>

Через конструктор, поле (`@Autowired`) и сеттер. Лучше через конструктор: зависимости видны явно, поля можно сделать `final`, объект нельзя создать в неполном состоянии, класс легко создать в unit-тесте без Spring.
</details>

<details><summary>5. Какие scope бывают у бинов?</summary>

`singleton` (по умолчанию) — один объект на весь контейнер; `prototype` — новый объект при каждом запросе бина; в веб-приложениях ещё `request` и `session`. Раз бин по умолчанию singleton, в его полях нельзя хранить данные конкретного пользователя: все запросы используют один объект.
</details>

<details><summary>6. Чем отличаются @Component, @Service, @Repository и @Controller?</summary>

Все объявляют бин. `@Component` — общий случай, остальные уточняют роль класса: `@Service` — бизнес-логика, `@Repository` — доступ к данным (плюс перевод ошибок базы в исключения Spring), `@Controller` — обработка веб-запросов. `@RestController` = `@Controller` + `@ResponseBody`: результат методов уходит в тело ответа (JSON), а не считается именем HTML-шаблона.
</details>

<details><summary>7. Что делает @SpringBootApplication? Что такое автоконфигурация?</summary>

Это `@Configuration` + `@EnableAutoConfiguration` + `@ComponentScan`. Автоконфигурация — Spring Boot смотрит на библиотеки в classpath и настройки и сам создаёт нужные бины. Есть драйвер БД и URL — будет DataSource, есть Spring Security — будет защита. Любую автонастройку можно переопределить своим бином или свойством.
</details>

<details><summary>8. Что такое Maven? Какие у него фазы и scope зависимостей?</summary>

Инструмент сборки: управляет зависимостями и жизненным циклом проекта по `pom.xml`. Основные фазы: `validate`, `compile`, `test`, `package`, `verify`, `install`, `deploy`; запуск фазы выполняет и все предыдущие. Scope: `compile`, `runtime`, `test`, `provided`. Альтернатива — Gradle.
</details>

<details><summary>9. Как Spring MVC обрабатывает HTTP-запрос?</summary>

Tomcat принимает запрос и передаёт его в DispatcherServlet. Тот по адресу и HTTP-методу находит метод контроллера (HandlerMapping), передаёт ему параметры из запроса, а результат превращает в ответ — например, через Jackson в JSON. Исключения при этом перехватывают обработчики `@ExceptionHandler`.
</details>

<details><summary>10. Что такое сервлет, контейнер сервлетов и J2EE/Jakarta EE?</summary>

Сервлет — Java-класс, который обрабатывает HTTP-запросы. Контейнер сервлетов (Tomcat, Jetty) принимает запросы по сети и вызывает сервлеты. Jakarta EE (бывшие J2EE и Java EE) — набор спецификаций серверной Java: Servlet, JPA, Bean Validation, JAX-RS, JAX-WS и другие. Spring Boot построен поверх части из них, поэтому в коде встречаются пакеты `jakarta.*`.
</details>

---

Дальше: [Урок 04. JDBC, JPA, Hibernate и Flyway](../04-jpa-hibernate/LESSON.md)
