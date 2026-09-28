package dev.polka.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Заголовок и описание, которые покажет Swagger UI (/swagger-ui.html).
 * @SecurityScheme добавляет в Swagger UI кнопку Authorize: вводишь email и пароль,
 * и Swagger сам отправляет их в каждом запросе (HTTP Basic).
 */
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
