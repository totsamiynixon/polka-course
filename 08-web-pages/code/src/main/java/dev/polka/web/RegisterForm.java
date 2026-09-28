package dev.polka.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Данные HTML-формы регистрации. */
public class RegisterForm {

    @NotBlank(message = "Укажите email")
    @Email(message = "Это не похоже на email")
    @Size(max = 255, message = "Email не длиннее 255 символов")
    private String email;

    @NotBlank(message = "Укажите имя")
    @Size(max = 100, message = "Имя не длиннее 100 символов")
    private String name;

    // BCrypt учитывает не больше 72 байт пароля, поэтому ограничиваем длину сверху
    @NotBlank(message = "Придумайте пароль")
    @Size(min = 8, max = 72, message = "Пароль — от 8 до 72 символов")
    private String password;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
