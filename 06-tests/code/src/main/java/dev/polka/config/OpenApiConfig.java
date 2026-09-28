package dev.polka.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;

/** Заголовок и описание, которые покажет Swagger UI (/swagger-ui.html). */
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "Полка API",
        version = "1.0",
        description = "Сервис общей библиотеки: каталог книг, выдача и возврат"))
public class OpenApiConfig {
}
