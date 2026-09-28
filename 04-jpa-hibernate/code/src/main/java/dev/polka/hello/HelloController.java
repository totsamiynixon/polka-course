package dev.polka.hello;

import java.time.LocalDateTime;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Первый контроллер. {@code @RestController} значит: методы этого класса отвечают
 * на HTTP-запросы, а то, что они возвращают, уходит клиенту как тело ответа.
 */
@RestController
public class HelloController {

    private final GreetingService greetingService;

    // Внедрение зависимости через конструктор: Spring сам передаст сюда бин GreetingService.
    // Мы нигде не пишем new GreetingService(...) — объекты создаёт и связывает Spring.
    public HelloController(GreetingService greetingService) {
        this.greetingService = greetingService;
    }

    // GET http://localhost:8080/hello?name=Анна  →  обычный текст
    @GetMapping("/hello")
    public String hello(@RequestParam(defaultValue = "мир") String name) {
        return greetingService.greet(name);
    }

    // GET http://localhost:8080/hello/json?name=Анна  →  JSON
    @GetMapping("/hello/json")
    public Greeting helloJson(@RequestParam(defaultValue = "мир") String name) {
        return new Greeting(greetingService.greet(name), LocalDateTime.now());
    }
}
