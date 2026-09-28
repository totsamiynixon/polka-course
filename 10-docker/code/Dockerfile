# Образ приложения «Полка». Сборка в два этапа (multi-stage build).

# ---------- Этап 1: собираем jar ----------
# Образ с полным JDK: в нём можно компилировать
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Сначала копируем только файлы сборки и скачиваем зависимости.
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
# В итоговом образе только JRE и готовый jar: JDK и Maven сюда не попадут,
# поэтому образ получается в разы меньше
FROM eclipse-temurin:21-jre
WORKDIR /app

# Запускаем приложение не от root — так безопаснее
RUN useradd --system --create-home polka
USER polka

COPY --from=build /workspace/target/polka-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
