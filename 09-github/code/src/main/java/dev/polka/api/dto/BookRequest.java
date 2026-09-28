package dev.polka.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Тело запроса на создание или изменение книги.
 * Аннотации — правила проверки. Они сработают, если перед параметром контроллера
 * стоит @Valid. При нарушении клиент получит 400 и список ошибок по полям.
 */
public record BookRequest(

        @NotBlank(message = "Укажите название")
        @Size(max = 255, message = "Название не длиннее 255 символов")
        String title,

        @NotBlank(message = "Укажите автора")
        @Size(max = 255, message = "Имя автора не длиннее 255 символов")
        String author,

        @Min(value = 1, message = "Год должен быть положительным")
        @Max(value = 2100, message = "Год не может быть больше 2100")
        Integer publishedYear, // необязательное поле: может прийти null

        @NotNull(message = "Укажите количество экземпляров")
        @Min(value = 1, message = "Нужен хотя бы один экземпляр")
        @Max(value = 1000, message = "Не больше 1000 экземпляров")
        Integer totalCopies) {
}
