package dev.polka.hello;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Сервис, который умеет здороваться.
 *
 * <p>Аннотация {@code @Service} говорит Spring: «создай один объект этого класса
 * и держи его у себя». Такой объект называется <b>бином</b>. Теперь любой другой бин
 * может попросить GreetingService через свой конструктор.
 */
@Service
public class GreetingService {

    private final String template;

    // @Value достаёт значение из application.yml: ключ polka.greeting
    public GreetingService(@Value("${polka.greeting}") String template) {
        this.template = template;
    }

    public String greet(String name) {
        return template.formatted(name);
    }
}
