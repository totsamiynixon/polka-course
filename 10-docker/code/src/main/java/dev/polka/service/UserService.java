package dev.polka.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.polka.domain.Role;
import dev.polka.domain.User;
import dev.polka.repository.UserRepository;

/** Регистрация читателей. */
@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User register(String email, String name, String rawPassword) {
        String normalizedEmail = email.trim().toLowerCase();
        if (users.existsByEmail(normalizedEmail)) {
            throw new BusinessRuleException("Пользователь с email " + normalizedEmail + " уже зарегистрирован");
        }
        // Храним не пароль, а его хэш: даже если базу украдут, паролей в ней не будет
        String passwordHash = passwordEncoder.encode(rawPassword);
        return users.save(new User(normalizedEmail, name.trim(), passwordHash, Role.USER));
    }
}
