package dev.polka;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Настоящий PostgreSQL для тестов. Testcontainers сам скачает образ, запустит контейнер
 * на свободном порту, а после тестов удалит его.
 *
 * <p>Подключается в тест аннотацией {@code @Import(TestcontainersConfiguration.class)}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection // Spring Boot сам возьмёт у контейнера адрес, логин и пароль БД
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:17")); // та же версия, что в docker-compose
    }
}
