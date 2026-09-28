package dev.polka.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import dev.polka.repository.UserRepository;

/**
 * Откуда Spring Security берёт пользователей — из нашей таблицы users.
 *
 * <p>При входе Spring Security вызовет loadUserByUsername(введённый email),
 * получит хэш пароля из БД и сам сравнит его с введённым паролем через PasswordEncoder.
 * Сравнивать пароли вручную нам не нужно.
 */
@Service
public class DbUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    public DbUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return users.findByEmail(email.trim().toLowerCase())
                .map(CurrentUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден: " + email));
    }
}
