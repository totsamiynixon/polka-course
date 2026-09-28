package dev.polka.repository;

/**
 * Проекция — «окно» на результат запроса. Это не сущность, а просто интерфейс
 * с геттерами: Spring Data сопоставит их с колонками результата по именам
 * (id → getId(), available → getAvailable() и т. д.).
 */
public interface BookAvailability {

    Long getId();

    String getTitle();

    String getAuthor();

    Integer getPublishedYear();

    int getTotalCopies();

    long getAvailable(); // вычисляемая колонка: сколько экземпляров свободно
}
