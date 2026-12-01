# Урок 10. Docker (бонус)

![Два контейнера для одной библиотеки. Приложение обращается к PostgreSQL по имени сервиса db.](../illustrations/10-docker/cover.svg)

> **Зачем для собеседования:** для стажёра Docker — не обязательное требование, но плюс: «умею упаковать приложение в образ и поднять с базой одной командой» выделяет. Вопросы про образ и контейнер, Dockerfile и Docker Compose встречаются часто. Если времени мало, этот урок можно пропустить и сразу перейти к [уроку 11](../11-interview/LESSON.md).
> **Время:** 2–3 часа.
> **Готовый код урока:** [code/](code/)
> **Обозначения:** ⌨️ — набери руками (тренируем память) · 📋 — можно скопировать (служебный код)

## Что сделаем

![Dockerfile — собрать образ → Compose — запустить app и db → Actuator — проверить состояние.](../illustrations/10-docker/chto-sdelaem.svg)

- Разберёмся, что такое образ и контейнер и чем контейнер отличается от виртуальной машины.
- Напишем Dockerfile и упакуем «Полку» в образ.
- Опишем в Docker Compose приложение вместе с базой: вся система поднимется одной командой.
- Добавим Actuator — служебный адрес «живо ли приложение».
- Обновим README: теперь для запуска проекта нужен только Docker.

---

## Часть 1. Теория

![Образ — содержит приложение. Контейнер — запускает его. Том — сохраняет данные БД.](../illustrations/10-docker/chast-1-teoriya.svg)

> Около 30 минут чтения.

### 1. Какую проблему решает Docker

![Образ — версия Java и JAR → Другой компьютер — загрузить тот же образ → Контейнер — то же окружение.](../illustrations/10-docker/1-kakuyu-problemu-reshaet-docker.svg)

Чтобы запустить «Полку» на чужом компьютере, нужно установить Java 21 правильной версии, PostgreSQL 17, создать базу и пользователя, поправить настройки. На каждом компьютере что-то пойдёт не так: другая версия Java, занятый порт, другая ОС. Знаменитое «а у меня работает».

**Docker** упаковывает программу **вместе со всем, что ей нужно для работы** — нужной версией Java, библиотеками, настройками — в один «ящик». Этот ящик запускается одинаково на любом компьютере, где есть Docker: у тебя, у коллеги, на сервере, в CI.

Два главных слова, их всегда спрашивают:

- **Образ (image)** — шаблон, «слепок» программы со всем окружением. Неизменяемый. Например, `postgres:17` — образ PostgreSQL 17.
- **Контейнер (container)** — **запущенный экземпляр** образа. Из одного образа можно запустить сколько угодно контейнеров.

Аналогия из Java: образ — это класс, контейнер — объект этого класса.

Образы хранятся в **реестрах** (registry). Главный публичный реестр — **Docker Hub**: оттуда Docker скачал `postgres:17` и `eclipse-temurin:21-jre`.

### 2. Контейнер и виртуальная машина

![Контейнер — процесс с общим ядром ОС. Виртуальная машина — своё ядро гостевой ОС.](../illustrations/10-docker/2-konteyner-i-virtual-naya-mashina.svg)

| | Виртуальная машина | Контейнер |
|---|---|---|
| Что внутри | Целая операционная система со своим ядром | Только программа и её библиотеки; ядро ОС общее с хостом |
| Размер | Гигабайты | Десятки–сотни мегабайт |
| Запуск | Минуты | Секунды |
| Изоляция | Полная | Достаточная для большинства задач, но слабее |

Контейнеры лёгкие и быстрые, поэтому на одном сервере их можно запустить десятки.

### 3. Dockerfile: рецепт образа

![FROM — базовый образ → COPY — файлы приложения → ENTRYPOINT — команда запуска.](../illustrations/10-docker/3-dockerfile-retsept-obraza.svg)

Образ собирается по **Dockerfile** — текстовому файлу с инструкциями, как собрать образ. Главные инструкции:

| Инструкция | Что делает |
|---|---|
| `FROM` | Взять за основу готовый образ (например, с Java) |
| `WORKDIR` | Перейти в папку внутри образа (создать, если её нет) |
| `COPY` | Скопировать файлы с компьютера в образ |
| `RUN` | Выполнить команду во время сборки образа (скачать библиотеки, собрать jar) |
| `USER` | От какого пользователя запускать программу |
| `EXPOSE` | Отметить, какой порт слушает программа (для документации) |
| `ENTRYPOINT` | Какую команду выполнить при запуске контейнера |

**Слои и кэш.** Каждая инструкция создаёт **слой** образа. Docker запоминает слои: если файлы для инструкции не поменялись, слой берётся из кэша, и сборка проходит мгновенно. Поэтому мы сначала копируем только `pom.xml` и скачиваем библиотеки, а исходники копируем потом. Пока `pom.xml` не менялся, библиотеки не скачиваются заново при каждой сборке.

### 4. Многоэтапная сборка (multi-stage build)

![Сборка — JDK и Maven → Готовый JAR — копия между этапами → Запуск — JRE и приложение.](../illustrations/10-docker/4-mnogoetapnaya-sborka-multi-stage-build.svg)

Чтобы собрать jar, нужны JDK и Maven. А чтобы запустить готовый jar, нужна только JRE. Тащить в итоговый образ JDK, Maven и исходники незачем: образ станет больше, а лишние программы — это лишние потенциальные уязвимости.

Поэтому Dockerfile делают в **два этапа**:

```
Этап 1 «build»: образ с JDK   →  копируем исходники  →  ./mvnw package  →  получили app.jar
                                                                               │
Этап 2 (итог):  образ с JRE   ←────────── копируем только app.jar ─────────────┘
```

Первый этап — «мастерская», которая после сборки выбрасывается. В итоговый образ попадают только JRE и готовый jar. Наш образ «Полки» получился размером **385 МБ**, и большая часть этого — сама Java.

### 5. Docker Compose: несколько контейнеров вместе

![Браузер на хосте открывает localhost:8080. В сети Compose контейнер app обращается к db:5432, а данные PostgreSQL хранятся в томе pgdata.](../illustrations/10-docker/5-docker-compose-neskol-ko-konteynerov-vmeste.svg)

«Полке» нужны два контейнера: база и приложение. Запускать их по одному командами с десятком параметров неудобно. **Docker Compose** описывает всю систему в одном файле `docker-compose.yml` и поднимает её одной командой.

Что важно понимать:

- **Сеть и имена сервисов.** Compose создаёт для сервисов общую сеть, в которой они находят друг друга **по имени сервиса**. Поэтому приложение подключается к базе по адресу `db:5432`, а не `localhost:5432`. У каждого контейнера свой `localhost` — сам контейнер. Это самая частая ошибка новичков.
- **Переменные окружения переопределяют `application.yml`.** Spring Boot понимает переменные вида `SPRING_DATASOURCE_URL` — это то же самое, что настройка `spring.datasource.url`: точки заменены на подчёркивания, буквы большие. Так один и тот же образ запускают с разными настройками: у тебя, на тестовом сервере, в бою.
- **Порядок запуска.** `depends_on` с условием `service_healthy` запустит приложение, только когда база не просто стартовала, а **готова принимать подключения**. Готовность проверяет `healthcheck`: Docker периодически выполняет команду `pg_isready`.
- **Тома (volumes)** хранят данные базы вне контейнера. Их удаляет только `docker compose down -v`.

### 6. Actuator: жив ли сервис

![Мониторинг — GET /actuator/health → Actuator — проверяет состояние → Ответ — status UP при успехе.](../illustrations/10-docker/6-actuator-zhiv-li-servis.svg)

Когда приложение работает на сервере, системам мониторинга нужно понимать, всё ли с ним в порядке. **Spring Boot Actuator** добавляет служебные адреса. Главный из них — `/actuator/health`:

```json
{"groups":["liveness","readiness"],"status":"UP"}
```

`UP` значит: приложение работает и подключено к базе. Если база отвалится, статус станет `DOWN`. Такой адрес опрашивают балансировщики, Kubernetes и мониторинг.

---

## Часть 2. Практика

![Образ — описать в Dockerfile → Сервисы — связать в Compose → Сайт — проверить в браузере.](../illustrations/10-docker/chast-2-praktika.svg)

### Шаг 0. Ветка под урок

![main — перейти в основную ветку → git pull — забрать изменения → lesson-10-docker — создать ветку урока.](../illustrations/10-docker/shag-0-vetka-pod-urok.svg)

```bash
git switch main && git pull  # перейти на main и при успехе забрать изменения с GitHub
git switch -c lesson-10-docker  # создать от main ветку этого урока и перейти в неё
```

### Шаг 1. Actuator

![Стартер Actuator — добавить зависимость → Health endpoint — открыть доступ → GET — прочитать status.](../illustrations/10-docker/shag-1-actuator.svg)

📋 **Можно скопировать** в `pom.xml`:

```xml
<!-- Actuator: служебные адреса, например /actuator/health — «живо ли приложение» -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

📋 В `application.yml` — какие служебные адреса открыть наружу (только `health`, остальные могут раскрыть лишнее):

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health
```

⌨️ В `SecurityConfig`, в цепочку для страниц, добавь правило: адрес проверки должен быть доступен без входа, иначе мониторинг не сможет его опросить.

```java
.requestMatchers("/actuator/health").permitAll() // проверка «живо ли» — без входа
```

Запусти приложение как обычно и открой http://localhost:8080/actuator/health — должно быть `"status":"UP"`.

### Шаг 2. Dockerfile

![21-jdk — собрать JAR → COPY --from=build — перенести артефакт → 21-jre — запустить app.jar.](../illustrations/10-docker/shag-2-dockerfile.svg)

Создай в корне репозитория файл `Dockerfile` (без расширения). ⌨️ **Набери руками** — умение прочитать и объяснить Dockerfile пригодится ([готовый файл](code/Dockerfile)):

```dockerfile
# ---------- Этап 1: собираем jar ----------
# Образ с полным JDK: в нём можно компилировать
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Сначала только файлы сборки и скачивание зависимостей.
# Docker кэширует каждый шаг: пока pom.xml не изменился, зависимости
# не будут скачиваться заново при каждой сборке образа.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Теперь исходники и сама сборка. Тесты здесь не запускаем: им нужен Docker
# (Testcontainers), а прогоняет их CI ещё до сборки образа.
COPY src src
RUN ./mvnw -B -q -DskipTests package

# ---------- Этап 2: запускаем ----------
# В итоговом образе только JRE и готовый jar
FROM eclipse-temurin:21-jre
WORKDIR /app

# Запускаем приложение не от root — так безопаснее
RUN useradd --system --create-home polka
USER polka

COPY --from=build /workspace/target/polka-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

Разберём незнакомое:

- `AS build` — даём первому этапу имя, чтобы во втором этапе взять из него файл: `COPY --from=build ...`.
- `dependency:go-offline` — скачать все библиотеки из `pom.xml` заранее, отдельным слоем.
- `-DskipTests` — не запускать тесты при сборке образа. Внутри сборки Docker нет Docker'а для Testcontainers, а тесты и так прогоняет CI.
- `useradd` + `USER polka` — по умолчанию программа в контейнере работает от `root`, суперпользователя. Если в приложении найдут уязвимость, злоумышленник получит права root внутри контейнера. Поэтому создаём обычного пользователя и запускаемся от него.

📋 Рядом создай `.dockerignore` — что **не** отправлять в Docker при сборке (как `.gitignore`, только для Docker):

```
target/
.git/
.github/
.idea/
*.iml
docs/
```

### Шаг 3. Приложение в Docker Compose

![db — проверка pg_isready → service_healthy — условие запуска → app — подключение к db:5432.](../illustrations/10-docker/shag-3-prilozhenie-v-docker-compose.svg)

Добавь в `docker-compose.yml` второй сервис — `app` — и проверку готовности базы. 📋 **Можно скопировать** ([готовый файл](code/docker-compose.yml)), но прочитай комментарии: именно про это спрашивают.

```yaml
services:
  db:
    image: postgres:17
    container_name: polka-db
    environment:
      POSTGRES_DB: polka
      POSTGRES_USER: polka
      POSTGRES_PASSWORD: polka
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:                  # как понять, что база готова принимать подключения
      test: ["CMD-SHELL", "pg_isready -U polka -d polka"]
      interval: 5s
      timeout: 3s
      retries: 10

  app:
    build: .                      # собрать образ по Dockerfile из этой папки
    container_name: polka-app
    depends_on:
      db:
        condition: service_healthy   # запускаться, только когда база здорова
    environment:
      # Переменные окружения переопределяют application.yml:
      # SPRING_DATASOURCE_URL — это spring.datasource.url, только в другой записи.
      # Хост — db (имя сервиса выше), а не localhost: у контейнера свой localhost.
      SPRING_DATASOURCE_URL: jdbc:postgresql://db:5432/polka
      SPRING_DATASOURCE_USERNAME: polka
      SPRING_DATASOURCE_PASSWORD: polka
      LOGGING_LEVEL_ORG_HIBERNATE_SQL: info   # в «боевом» запуске SQL в лог не пишем
    ports:
      - "8080:8080"

volumes:
  pgdata:
```

**Важно — поменялась команда для разработки.** Раньше `docker compose up -d` запускал только базу. Теперь он запустит и приложение, и оно займёт порт 8080, мешая запуску из IDEA. Поэтому для разработки теперь пишем с именем сервиса:

```bash
docker compose up -d db     # только база — как раньше, для работы в IDEA
```

### Шаг 4. Поднимаем всё одной командой

![docker compose — up --build → Браузер — открыть сайт → health — проверить UP.](../illustrations/10-docker/shag-4-podnimaem-vse-odnoy-komandoy.svg)

Останови приложение в IDEA (порт 8080 должен быть свободен). Начнём с чистой базы — так ты увидишь весь запуск с нуля, как на новом сервере:

```bash
docker compose down -v      # удалить старую базу вместе с данными
docker compose up --build
```

- `--build` — пересобрать образ приложения по Dockerfile.
- Без `-d` вывод контейнеров идёт прямо в терминал — удобно смотреть в первый раз.

Первая сборка займёт около трёх минут: Docker скачает образы с Java, а Maven — все библиотеки. Дальше ты увидишь, как:

1. стартует `polka-db` и становится **healthy** (проверка `pg_isready` прошла);
2. только после этого стартует `polka-app`;
3. Flyway применяет миграции: `Successfully applied 3 migrations to schema "public", now at version v3`;
4. приложение запускается: `Started PolkaApplication in 8.05 seconds`.

Проверь:

- http://localhost:8080 — сайт работает, войди как `admin@polka.dev` / `password`;
- http://localhost:8080/actuator/health — `"status":"UP"`. Тот же адрес можно открыть в Postman (`GET`, без логина) или командой `curl -s http://localhost:8080/actuator/health`;
- API в контейнере работает так же, как из IDEA. Проверь его привычным способом: в Postman запусти коллекцию урока 07 целиком (правый клик → **Run collection** → **Run**) — база свежая, все проверки должны быть зелёными. Или выполни curl-команды из урока 07, шаг 8.

Полезные команды (в другом окне терминала):

```bash
docker compose ps                 # какие контейнеры запущены и их статус
docker compose logs -f app        # логи приложения в реальном времени (Ctrl+C — выйти из просмотра)
docker exec polka-app whoami      # от кого работает приложение → polka, а не root
docker images | grep polka        # образ и его размер (~385 МБ)
docker compose down               # остановить всё (данные базы сохранятся)
```

`docker compose down -v` удалит ещё и данные базы.

### Шаг 5. README

![Клонировать — получить проект → Compose — запустить по README → Браузер — открыть адрес сайта.](../illustrations/10-docker/shag-5-readme.svg)

Обнови раздел «Как запустить» в `README.md`: теперь для запуска нужен только Docker. 📋 **Можно скопировать** из [code/README.md](code/README.md):

````markdown
## Как запустить

Нужен только Docker — приложение и база поднимаются одной командой:

```bash
git clone https://github.com/ТВОЁ-ИМЯ/polka.git
cd polka
docker compose up --build
```
````

И добавь `Docker` в список технологий. Раздел для разработки — с `docker compose up -d db` и `./mvnw spring-boot:run`.

**Сверка рабочего дерева после шага 5** · ветка `lesson-10-docker`

```text
polka/
├── pom.xml                                              шаг 1 · Actuator
├── src/main/
│   ├── resources/application.yml                        шаг 1 · health
│   └── java/dev/polka/config/SecurityConfig.java        шаг 1 · доступ к health
├── Dockerfile                                           шаг 2
├── .dockerignore                                        шаг 2
├── docker-compose.yml                                   шаг 3 · сервисы app и db
└── README.md                                            шаг 5 · запуск в Docker
```

В корне рядом лежат `Dockerfile`, `docker-compose.yml` и `pom.xml`. На шаге 4 состояние контейнеров показывает `docker compose ps`, данные PostgreSQL хранятся в томе `pgdata`.

---

## Проверь себя

![app и db — оба запущены. Данные — живут в томе. Health — вернул UP.](../illustrations/10-docker/prover-sebya.svg)

- [ ] `docker compose up --build` поднимает базу и приложение, сайт открывается на http://localhost:8080.
- [ ] `/actuator/health` отвечает `UP`.
- [ ] `docker exec polka-app whoami` отвечает `polka`.
- [ ] Ты можешь объяснить, почему приложение подключается к `db:5432`, а не к `localhost:5432`.

## Сверься с готовым кодом

![Симптом — найти шаг урока → Папка code — открыть файл из этого шага → Сравнение — проверить разницу в поведении.](../illustrations/shared/sver-sya-s-gotovym-kodom.svg)

[code/](code/) — полностью рабочий проект: `Dockerfile`, `.dockerignore`, `docker-compose.yml`, README.

## Частые ошибки

![База в другом контейнере — используй имя db. Занят порт 8080 — проверь локальный запуск.](../illustrations/10-docker/chastye-oshibki.svg)

| Симптом | Причина | Что делать |
|---|---|---|
| `Connection to localhost:5432 refused` в логах `polka-app` | В контейнере приложения указан `localhost` | Хост базы — имя сервиса: `jdbc:postgresql://db:5432/polka` |
| `Bind for 0.0.0.0:8080 failed: port is already allocated` | Порт 8080 занят приложением из IDEA | Останови приложение в IDEA |
| `./mvnw: not found` или `sh\r` при сборке образа | У `mvnw` окончания строк Windows (CRLF) | Проверь `.gitattributes` (`/mvnw text eol=lf`), пересохрани `mvnw` с LF |
| Изменения в коде не видны в контейнере | Образ не пересобран | `docker compose up --build` |
| После `docker compose down` пропали данные | Выполнили `down -v` | `-v` удаляет тома; без него данные сохраняются |

## Сохрани работу

![Ветка урока — сохранить коммиты → Pull request — проверить и слить → Локальная main — забрать изменения.](../illustrations/shared/sokhrani-rabotu.svg)

```bash
git add .  # подготовить изменения в корне проекта и его подпапках
# Сохранить подготовленные правки в локальной истории с сообщением после -m.
git commit -m "Docker: многоэтапный Dockerfile, приложение и база в Compose, Actuator"
git push -u origin lesson-10-docker  # отправить ветку на GitHub и связать её с удалённой веткой
```

Открой pull request — CI должен быть зелёным — и слей его в `main`.

## Как рассказать на собеседовании

![Задача — повторяемый запуск → Решение — Compose с двумя сервисами → Проверка — сайт и health.](../illustrations/10-docker/kak-rasskazat-na-sobesedovanii.svg)

> «Приложение упаковано в Docker-образ многоэтапной сборкой: на первом этапе Maven собирает jar в образе с JDK, в итоговый образ попадает только JRE и jar, а приложение запускается не от root. Через Docker Compose вся система — приложение и PostgreSQL — поднимается одной командой. Приложение стартует только после того, как база прошла healthcheck. Настройки передаются переменными окружения, поэтому один и тот же образ работает в любом окружении. Для мониторинга подключён Actuator с `/actuator/health`.»

**В резюме:** Docker, Docker Compose, Spring Boot Actuator.

---

## Топ-10 вопросов с собеседований

![Образ — шаблон запуска. Контейнер — экземпляр образа. Том — данные вне контейнера.](../illustrations/10-docker/top-10-voprosov-s-sobesedovaniy.svg)

<details><summary>1. Что такое Docker и зачем он нужен?</summary>

![Образ — версия Java и JAR → Другой компьютер — загрузить тот же образ → Контейнер — то же окружение.](../illustrations/10-docker/1-kakuyu-problemu-reshaet-docker.svg)

Платформа для запуска приложений в контейнерах: программа упаковывается вместе со всем окружением (версия Java, библиотеки, настройки) и одинаково работает на любой машине с Docker. Решает проблему «у меня работает», упрощает развёртывание и масштабирование.
</details>

<details><summary>2. Чем образ отличается от контейнера?</summary>

![Образ — содержит приложение. Контейнер — запускает его. Том — сохраняет данные БД.](../illustrations/10-docker/chast-1-teoriya.svg)

Образ — неизменяемый шаблон (слои файловой системы плюс команда запуска). Контейнер — запущенный экземпляр образа; из одного образа можно запустить много контейнеров. Как класс и объект.
</details>

<details><summary>3. Чем контейнер отличается от виртуальной машины?</summary>

![Контейнер — процесс с общим ядром ОС. Виртуальная машина — своё ядро гостевой ОС.](../illustrations/10-docker/2-konteyner-i-virtual-naya-mashina.svg)

Виртуальная машина содержит целую ОС со своим ядром — гигабайты и минуты на запуск. Контейнер использует ядро хоста и содержит только приложение и его библиотеки — мегабайты и секунды. Изоляция у контейнера слабее, но для большинства задач достаточная.
</details>

<details><summary>4. Какие инструкции Dockerfile ты знаешь?</summary>

![FROM — базовый образ → COPY — файлы приложения → ENTRYPOINT — команда запуска.](../illustrations/10-docker/3-dockerfile-retsept-obraza.svg)

`FROM` — базовый образ, `WORKDIR` — рабочая папка, `COPY` — скопировать файлы, `RUN` — выполнить команду при сборке, `ENV` — переменная окружения, `EXPOSE` — порт, `USER` — пользователь, `ENTRYPOINT`/`CMD` — команда запуска контейнера.
</details>

<details><summary>5. Что такое слои образа и как ускорить сборку?</summary>

![pom.xml — слой зависимостей → src — отдельный слой кода → Повторная сборка — переиспользует ранние слои.](../illustrations/10-docker/otvet-5-chto-takoe-sloi-obraza-i-kak-uskorit-sborku.svg)

Каждая инструкция Dockerfile создаёт слой, Docker кэширует слои и пересобирает только изменившиеся и всё после них. Поэтому сначала копируют файлы, которые меняются редко (`pom.xml`, скачивание зависимостей), а исходники — в конце.
</details>

<details><summary>6. Что такое многоэтапная сборка?</summary>

![Сборка — JDK и Maven → Готовый JAR — копия между этапами → Запуск — JRE и приложение.](../illustrations/10-docker/4-mnogoetapnaya-sborka-multi-stage-build.svg)

Dockerfile с несколькими `FROM`: на первом этапе собирается приложение (JDK, Maven, исходники), в итоговый образ копируется только результат (jar) поверх лёгкого базового образа (JRE). Итоговый образ меньше и безопаснее.
</details>

<details><summary>7. Что такое Docker Compose?</summary>

![Браузер на хосте открывает localhost:8080. В сети Compose контейнер app обращается к db:5432, а данные PostgreSQL хранятся в томе pgdata.](../illustrations/10-docker/5-docker-compose-neskol-ko-konteynerov-vmeste.svg)

Инструмент для описания и запуска многоконтейнерной системы одним файлом `docker-compose.yml`: сервисы, их образы, переменные окружения, порты, тома, зависимости. Поднимается командой `docker compose up`.
</details>

<details><summary>8. Как контейнеры в Compose находят друг друга?</summary>

![Браузер на хосте открывает localhost:8080. В сети Compose контейнер app обращается к db:5432, а данные PostgreSQL хранятся в томе pgdata.](../illustrations/10-docker/5-docker-compose-neskol-ko-konteynerov-vmeste.svg)

Compose создаёт общую сеть, в которой сервисы доступны по именам: приложение подключается к базе по адресу `db:5432`. `localhost` внутри контейнера — это сам контейнер, а не другая машина или сервис.
</details>

<details><summary>9. Как передать настройки в приложение в контейнере?</summary>

![Compose — переменная окружения → Spring — читает значение → DataSource — подключение к db.](../illustrations/10-docker/otvet-9-kak-peredat-nastroyki-v-prilozhenie-v-konteynere.svg)

Через переменные окружения: Spring Boot сам сопоставляет `SPRING_DATASOURCE_URL` с настройкой `spring.datasource.url`. Так один образ запускают с разными настройками в разных окружениях; секреты тоже передают так, а не зашивают в образ.
</details>

<details><summary>10. Что такое Actuator и healthcheck?</summary>

![Мониторинг — GET /actuator/health → Actuator — проверяет состояние → Ответ — status UP при успехе.](../illustrations/10-docker/6-actuator-zhiv-li-servis.svg)

Spring Boot Actuator добавляет служебные эндпоинты, главный — `/actuator/health` (UP/DOWN с учётом подключения к базе); его опрашивают мониторинг и оркестраторы. Healthcheck в Docker — команда, которой Docker периодически проверяет, что сервис работает; `depends_on: condition: service_healthy` ждёт этой проверки перед запуском зависимого сервиса.
</details>

---

Дальше: [Урок 11. Скрининг и собеседование](../11-interview/LESSON.md)
