package dev.polka.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Настройки безопасности. Spring Security — это цепочка фильтров, через которую
 * проходит каждый запрос ДО контроллера. Здесь две цепочки: для API и для страниц.
 * Правила внутри цепочки проверяются сверху вниз, срабатывает первое подходящее.
 */
@Configuration
public class SecurityConfig {

    /**
     * Цепочка №1 — REST API (всё, что начинается с /api/).
     * Клиент присылает логин и пароль в КАЖДОМ запросе (HTTP Basic), сессий нет.
     * Order(1): эта цепочка проверяется первой.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/books/**").permitAll()
                        .requestMatchers("/api/books/**", "/api/loans/overdue").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF-атака использует то, что браузер сам прикладывает cookie сессии.
                // У API сессии нет, логин и пароль клиент передаёт явно — защита от CSRF здесь не нужна.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /**
     * Цепочка №2 — HTML-страницы: форма входа, после входа — сессия в cookie JSESSIONID.
     * Защита от CSRF включена по умолчанию: Thymeleaf сам добавляет токен в каждую форму.
     */
    @Bean
    @Order(2)
    public SecurityFilterChain webSecurity(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/register", "/css/**", "/error").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll() // проверка «живо ли» — без входа
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login") // наша страница входа вместо стандартной
                        .permitAll())
                .logout(Customizer.withDefaults()); // POST /logout → выход → /login?logout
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
