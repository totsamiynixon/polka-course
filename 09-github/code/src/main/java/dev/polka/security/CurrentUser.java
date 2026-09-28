package dev.polka.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import dev.polka.domain.Role;
import dev.polka.domain.User;

/**
 * Вошедший пользователь в понимании Spring Security.
 *
 * <p>Spring Security не знает про нашу сущность User — он работает с интерфейсом
 * UserDetails: логин, хэш пароля и список прав. Этот класс — «переходник»
 * между ними. После входа объект хранится в сессии, а в контроллер его можно
 * получить параметром {@code @AuthenticationPrincipal CurrentUser me}.
 */
public class CurrentUser implements UserDetails {

    private final Long id;
    private final String email;
    private final String name;
    private final String passwordHash;
    private final Role role;

    public CurrentUser(User user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.name = user.getName();
        this.passwordHash = user.getPassword();
        this.role = user.getRole();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Role getRole() {
        return role;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    // Логином у нас служит email
    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    // Права пользователя. hasRole("ADMIN") в SecurityConfig ищет право с приставкой ROLE_:
    // роль ADMIN → право ROLE_ADMIN
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
}
