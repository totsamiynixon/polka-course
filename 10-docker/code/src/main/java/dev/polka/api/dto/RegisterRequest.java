package dev.polka.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Тело запроса на регистрацию. */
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
