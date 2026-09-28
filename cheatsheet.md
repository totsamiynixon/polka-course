# Шпаргалка команд

Все команды — для терминала **Git Bash** (на Windows) или обычного терминала (macOS, Linux).

## Git

| Команда | Что делает |
|---|---|
| `git status` | Что изменилось, что уже в индексе. Когда запуталась — начни с неё |
| `git add файл` / `git add .` | Добавить изменения в индекс (подготовить к коммиту) |
| `git commit -m "Сообщение"` | Сохранить подготовленные изменения |
| `git push` | Отправить коммиты на GitHub |
| `git push -u origin имя-ветки` | Первый push новой ветки |
| `git pull` | Забрать и применить изменения с GitHub |
| `git switch -c имя-ветки` | Создать ветку и перейти в неё |
| `git switch main` | Перейти в ветку `main` |
| `git branch` | Список веток |
| `git branch -d имя-ветки` | Удалить слитую ветку |
| `git log --oneline --graph` | Короткая история с веточками |
| `git diff` | Что именно поменялось в файлах |
| `git restore файл` | Отменить незакоммиченные изменения файла |
| `git restore --staged файл` | Убрать файл из индекса (правки останутся) |
| `git commit --amend` | Исправить последний, ещё не отправленный коммит |
| `git revert <хэш>` | Отменить отправленный коммит новым коммитом |
| `git stash` / `git stash pop` | Отложить незакоммиченные правки и вернуть их |

Урок каждого дня: `git switch main && git pull` → `git switch -c lesson-NN-...` → коммиты → `git push -u origin lesson-NN-...` → pull request на GitHub → Merge.

## Docker

| Команда | Что делает |
|---|---|
| `docker compose up -d` | Запустить сервисы из `docker-compose.yml` в фоне |
| `docker compose up -d db` | Запустить только базу (с урока 10, когда в compose есть и приложение) |
| `docker compose up --build` | Пересобрать образ приложения и запустить всё |
| `docker compose down` | Остановить (данные базы сохранятся) |
| `docker compose down -v` | Остановить и **удалить данные** базы |
| `docker compose ps` | Какие сервисы запущены |
| `docker compose logs -f app` | Логи приложения в реальном времени |
| `docker ps` | Все запущенные контейнеры |
| `docker exec -it polka-db psql -U polka -d polka` | Консоль PostgreSQL внутри контейнера (`\q` — выход) |
| `docker images` | Скачанные и собранные образы |

## Maven

| Команда | Что делает |
|---|---|
| `./mvnw spring-boot:run` | Запустить приложение |
| `./mvnw test` | Прогнать тесты |
| `./mvnw package` | Скомпилировать, прогнать тесты, собрать jar в `target/` |
| `./mvnw verify` | Всё то же плюс проверки после упаковки (так запускает CI) |
| `./mvnw -DskipTests package` | Собрать jar без тестов |
| `java -jar target/polka-0.0.1-SNAPSHOT.jar` | Запустить собранный jar |

## curl — запросы к API

| Команда | Что делает |
|---|---|
| `curl -s URL` | GET-запрос, вывести тело ответа |
| `curl -s -i URL` | То же плюс статус и заголовки ответа |
| `curl -s -u anna@polka.dev:password URL` | Запрос с логином и паролем (HTTP Basic) |
| `curl -s -X POST URL -H "Content-Type: application/json" -d '{"bookId":5}'` | POST с JSON в теле |
| `curl -s -X DELETE URL` | DELETE-запрос |
| `curl -s -G URL --data-urlencode "query=код"` | GET с параметром, в котором кириллица |
| `curl -s -o /dev/null -w "%{http_code}\n" URL` | Вывести только код ответа |

На Windows запускай curl в Git Bash: в PowerShell `curl` — другая команда. Если вместо русских букв приходят `????` или кракозябры — урок 00, шаг 6: одна строка `alias curl='/c/Windows/System32/curl.exe'` в `~/.bashrc`.

## Postman — запросы к API мышкой

| Где | Что там |
|---|---|
| Список слева от адреса | Метод: `GET`, `POST`, `PUT`, `DELETE` |
| Вкладка **Params** | Параметры адреса (`?size=3&query=код`); русские буквы Postman закодирует сам |
| Вкладка **Authorization** → **Basic Auth** | Логин и пароль (как `curl -u`). *Inherit auth from parent* — взять у папки или коллекции |
| Вкладка **Headers** | Заголовки запроса (как `curl -H`) |
| Вкладка **Body** → **raw** → **JSON** | JSON в теле запроса (как `curl -d`). Не *Text* — иначе сервер ответит 415 |
| Вкладка **Scripts** → **Post-response** | Проверки ответа (`pm.test(...)`), в старых версиях — вкладка **Tests** |
| Ответ: статус справа, вкладки **Body**, **Headers**, **Test Results** | Код ответа, тело, заголовки, результаты проверок |
| `Ctrl+S` | Сохранить запрос в коллекцию |
| **Import** | Загрузить коллекцию из файла `.json` или вставить curl-команду |
| Правый клик по коллекции → **Run collection** | Выполнить все запросы подряд и увидеть итог проверок |
| Значок **`</>`** справа | Показать текущий запрос как curl-команду |

Готовые коллекции курса: [урок 05](05-rest-api/postman/polka-05-rest-api.postman_collection.json) (заголовок `X-User-Id`), [урок 07](07-security/postman/polka-07-security.postman_collection.json) (логин и пароль, подходит и для уроков 08–10). Ожидаемые ответы в них рассчитаны на свежую базу: `docker compose down -v` → `docker compose up -d` → перезапустить приложение.

## Адреса приложения

| Адрес | Что там |
|---|---|
| http://localhost:8080 | Сайт «Полки» |
| http://localhost:8080/swagger-ui.html | Документация API, можно отправлять запросы |
| http://localhost:8080/actuator/health | Живо ли приложение (с урока 10) |
| `localhost:5432`, база `polka`, пользователь и пароль `polka` | PostgreSQL для DBeaver |

Тестовые пользователи (с урока 07): `admin@polka.dev` (администратор), `anna@polka.dev`, `boris@polka.dev`, `vera@polka.dev`, `gleb@polka.dev`. Пароль у всех: `password`.

## Горячие клавиши IntelliJ IDEA (Windows / macOS)

| Клавиши | Что делает |
|---|---|
| `Alt+Enter` / `⌥↩` | Быстрое исправление: подключить импорт, создать метод |
| `Alt+Insert` / `⌘N` | Сгенерировать код: конструктор, геттеры, equals/hashCode |
| `Shift` два раза | Найти что угодно: класс, файл, действие |
| `Ctrl+Alt+L` / `⌥⌘L` | Отформатировать код |
| `Ctrl+D` / `⌘D` | Сравнить два выделенных файла или папки |
| `Ctrl+/` / `⌘/` | Закомментировать строку |
| `Shift+F6` | Переименовать везде |
| `Ctrl+B` / `⌘B` | Перейти к объявлению |
| `Shift+F10` / `⌃R` | Запустить |
