package dev.polka.api.dto;

import dev.polka.domain.Role;
import dev.polka.domain.User;

/** Пользователь в ответе API. Хэша пароля здесь нет — наружу он не уходит никогда. */
public record UserResponse(Long id, String email, String name, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getName(), user.getRole());
    }
}
