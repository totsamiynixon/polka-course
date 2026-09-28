package dev.polka.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Класс с настройками. Методы с @Bean создают бины «вручную» — когда класс не наш
 * (Clock из JDK, на него не повесишь @Component) или его нужно как-то настроить.
 */
@Configuration
public class ClockConfig {

    /**
     * Часы приложения. Сервисы берут текущее время отсюда, а не из LocalDateTime.now().
     * Зачем: в тестах (урок 06) подставим «замороженные» часы и проверим,
     * что срок возврата — ровно через 14 дней.
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
