package dev.polka.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Настройки безопасности. Spring Security — это цепочка фильтров, через которую
 * проходит каждый запрос ДО контроллера. Здесь мы описываем, кого и куда пускать.
 * Правила проверяются сверху вниз, срабатывает первое подходящее.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // без входа: регистрация, просмотр каталога, документация и страница ошибки
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/books/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // только администратор: изменять каталог и смотреть просрочки
                        .requestMatchers("/api/books/**", "/api/loans/overdue").hasRole("ADMIN")
                        // всё остальное — любой вошедший пользователь
                        .anyRequest().authenticated())
                // HTTP Basic: логин и пароль приходят в заголовке Authorization в КАЖДОМ запросе
                .httpBasic(Customizer.withDefaults())
                // сервер не создаёт сессий: каждый запрос проверяется заново
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF-атака использует то, что браузер сам прикладывает cookie сессии.
                // Сессии у нас нет, логин и пароль клиент передаёт явно — эта защита здесь не нужна.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /**
     * Как хэшировать пароли. BCrypt — медленный алгоритм с солью:
     * одинаковые пароли дают разные хэши, а подбор перебором очень дорогой.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
