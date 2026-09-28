package dev.polka.hello;

import java.time.LocalDateTime;

/**
 * Ответ в формате JSON. Record — это короткая запись неизменяемого класса с полями,
 * конструктором, геттерами, equals/hashCode и toString. Spring сам превратит его в JSON:
 * {"text": "...", "createdAt": "..."}
 */
public record Greeting(String text, LocalDateTime createdAt) {
}
